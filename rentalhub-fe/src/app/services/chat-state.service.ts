import { Injectable, OnDestroy, computed, inject, signal } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { Subject, interval, takeUntil } from 'rxjs';

import { ApiSuccess } from '../models/auth.model';
import { ChatMessage, Conversation } from '../models/chat.model';
import { PageData } from '../models/paging.model';
import { AuthService } from './auth.service';
import { ChatBadgeService } from './chat-badge.service';
import { HttpService } from './http-service';
import { describeLoadError } from '../utils/http/api-error';

/** Kích thước trang khi tải hội thoại và tin nhắn. */
const PAGE_SIZE = 20;
/**
 * Chu kỳ polling dùng chung — CHỈ service này poll (một connection/API loop
 * duy nhất), trang /chat và widget cùng đọc state từ đây nên không bao giờ
 * gọi API trùng nhau.
 */
const POLL_INTERVAL_MS = 3000;

/**
 * Nguồn trạng thái chat dùng chung cho trang /chat và Floating Chat Widget:
 * - Danh sách hội thoại + hội thoại đang chọn + tin nhắn của hội thoại đó.
 * - Polling nhẹ 3s: tin mới tự hiện, badge chưa đọc tự cập nhật.
 * - Gửi tin nhắn, đánh dấu đã đọc — mọi UI mở cùng lúc đều đồng bộ tức thì.
 */
@Injectable({ providedIn: 'root' })
export class ChatStateService implements OnDestroy {
  private readonly http = inject(HttpService);
  private readonly auth = inject(AuthService);
  private readonly chatBadge = inject(ChatBadgeService);
  private readonly destroy$ = new Subject<void>();

  /** Danh sách hội thoại (mới hoạt động trước). */
  readonly conversations = signal<Conversation[]>([]);
  readonly conversationsLoading = signal(true);
  readonly conversationsError = signal('');

  /** Hội thoại đang mở — null khi đang ở danh sách. */
  readonly selectedConversation = signal<Conversation | null>(null);
  /** Tin nhắn của hội thoại đang mở: cũ trên, mới dưới như chat thực tế. */
  readonly messages = signal<ChatMessage[]>([]);
  readonly messagesLoading = signal(false);
  readonly messagesError = signal('');

  readonly draft = signal('');
  readonly sending = signal(false);
  readonly sendError = signal('');

  /** ID hội thoại đang mở — widget và trang chat cùng tra nhanh. */
  readonly selectedConversationId = computed(() => this.selectedConversation()?.id ?? null);

  private pollSeq = 0;
  private pollStarted = false;

  /** Bắt đầu polling dùng chung — gọi một lần duy nhất (layout khởi động). */
  ensurePolling(): void {
    if (this.pollStarted) return;
    this.pollStarted = true;
    interval(POLL_INTERVAL_MS)
      .pipe(takeUntil(this.destroy$))
      .subscribe(() => this.refreshQuietly());
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  /** Tải (hoặc tải lại) danh sách hội thoại. */
  loadConversations(): void {
    this.conversationsLoading.set(true);
    this.conversationsError.set('');

    this.http.conversations(0, PAGE_SIZE).subscribe({
      next: (res: ApiSuccess<PageData<Conversation>>) => {
        this.conversations.set(res.data?.content ?? []);
        this.conversationsLoading.set(false);
      },
      error: (err: HttpErrorResponse) => {
        this.conversationsLoading.set(false);
        this.conversationsError.set(describeLoadError(err, 'Không thể tải danh sách hội thoại.'));
      }
    });
  }

  /** Mở một hội thoại: nạp tin nhắn + đánh dấu đã đọc. */
  openConversation(conversation: Conversation): void {
    if (this.selectedConversation()?.id === conversation.id) return;

    this.selectedConversation.set(conversation);
    this.messages.set([]);
    this.messagesError.set('');
    this.sendError.set('');
    this.loadMessages(conversation);
    this.markRead(conversation);
  }

  /** Đóng hội thoại, về danh sách (giữ nguyên dữ liệu list). */
  closeConversation(): void {
    this.selectedConversation.set(null);
    this.messages.set([]);
    this.messagesError.set('');
    this.sendError.set('');
  }

  /** Gửi tin nhắn trong hội thoại đang mở; trả về true nếu đã đẩy lên API. */
  sendMessage(): boolean {
    const conversation = this.selectedConversation();
    const content = this.draft().trim();
    if (!conversation || !content || this.sending()) return false;

    this.sending.set(true);
    this.sendError.set('');

    this.http.sendChatMessage(conversation.id, { content }).subscribe({
      next: (res: ApiSuccess<ChatMessage>) => {
        this.sending.set(false);
        this.draft.set('');
        const sent = res.data;
        if (sent) {
          // Chat thực tế: tin mới nằm ở cuối khung chat.
          this.messages.update((list) => [...list, sent]);
          this.applyLastMessage(conversation.id, {
            id: sent.id,
            senderId: sent.senderId,
            senderName: sent.senderName,
            content: sent.content,
            sentAt: sent.sentAt
          });
        }
      },
      error: (err: HttpErrorResponse) => {
        this.sending.set(false);
        this.sendError.set(describeLoadError(err, 'Không thể gửi tin nhắn.'));
      }
    });
    return true;
  }

  /** Xoá lỗi gửi (khi mở hội thoại khác hoặc đóng widget). */
  clearSendError(): void {
    this.sendError.set('');
  }

  /** Mở hội thoại theo tin đăng (nút "Nhắn tin" trên trang bài đăng). */
  openByPostId(postId: number, onDone?: () => void): void {
    this.http.createConversation({ postId }).subscribe({
      next: (res: ApiSuccess<Conversation>) => {
        if (res.data) {
          this.openConversation(res.data);
          onDone?.();
        }
      },
      error: (err: HttpErrorResponse) => {
        this.conversationsError.set(
          describeLoadError(err, 'Không thể mở hội thoại cho tin đăng này.')
        );
      }
    });
  }

  /** Polling: làm mới list + hội thoại đang mở mà không gián đoạn UI. */
  private refreshQuietly(): void {
    const seq = ++this.pollSeq;
    this.http.conversations(0, PAGE_SIZE).subscribe({
      next: (res: ApiSuccess<PageData<Conversation>>) => {
        if (seq !== this.pollSeq) return;
        const fresh = res.data?.content ?? [];
        this.conversations.set(fresh);
        // Hội thoại đang mở: thay bằng bản mới (lastMessage/unreadCount mới nhất).
        const selected = this.selectedConversation();
        if (selected) {
          const updated = fresh.find((c) => c.id === selected.id);
          if (updated) this.selectedConversation.set(updated);
        }
      },
      error: () => {
        // Polling lỗi tạm thời bỏ qua — lần sau sẽ thử lại.
      }
    });

    const selected = this.selectedConversation();
    if (selected) {
      const conversationId = selected.id;
      this.http.chatMessages(conversationId, 0, PAGE_SIZE).subscribe({
        next: (res: ApiSuccess<PageData<ChatMessage>>) => {
          if (seq !== this.pollSeq) return;
          if (this.selectedConversation()?.id !== conversationId) return;
          const current = this.messages();
          const previousLastId = current.length ? current[current.length - 1].id : 0;
          // BE trả mới nhất trước → đảo lại: cũ trên, mới dưới.
          const merged = (res.data?.content ?? []).slice().reverse();
          this.messages.set(merged);
          // Có tin mới hơn tin đang hiển thị cuối → UI tự cuộn xuống đáy.
          const newLast = merged[merged.length - 1];
          this.hasNewMessages.set(!!newLast && newLast.id !== previousLastId);
        },
        error: () => {
          // Bỏ qua lỗi polling — giữ nguyên tin nhắn hiện tại.
        }
      });
    }
  }

  /** Signal "có tin mới vừa về" — UI đọc rồi tự clear sau khi cuộn. */
  readonly hasNewMessages = signal(false);

  acknowledgeNewMessages(): void {
    this.hasNewMessages.set(false);
  }

  private loadMessages(conversation: Conversation): void {
    this.messagesLoading.set(true);

    this.http.chatMessages(conversation.id, 0, PAGE_SIZE).subscribe({
      next: (res: ApiSuccess<PageData<ChatMessage>>) => {
        if (this.selectedConversation()?.id !== conversation.id) return;
        // BE trả mới nhất trước → đảo lại: cũ trên, mới dưới như chat thực tế.
        this.messages.set((res.data?.content ?? []).slice().reverse());
        this.messagesLoading.set(false);
        this.hasNewMessages.set(true);
      },
      error: (err: HttpErrorResponse) => {
        if (this.selectedConversation()?.id !== conversation.id) return;
        this.messagesLoading.set(false);
        this.messagesError.set(describeLoadError(err, 'Không thể tải lịch sử tin nhắn.'));
      }
    });
  }

  private markRead(conversation: Conversation): void {
    this.http.markConversationRead(conversation.id).subscribe({
      next: () => {
        conversation.unreadCount = 0;
        this.conversations.update((list) =>
          list.map((c) => (c.id === conversation.id ? { ...c, unreadCount: 0 } : c))
        );
        // Đồng bộ badge mục "Tin nhắn" trên menu ngay.
        this.chatBadge.refresh();
      },
      error: () => {
        // Đánh dấu đã đọc lỗi thì giữ nguyên badge — lần polling sau thử lại.
      }
    });
  }

  /** Cập nhật preview tin cuối trong danh sách (sau khi gửi thành công). */
  private applyLastMessage(conversationId: number, lastMessage: NonNullable<Conversation['lastMessage']>): void {
    this.conversations.update((list) =>
      list.map((c) =>
        c.id === conversationId
          ? { ...c, lastMessage, updatedAt: lastMessage.sentAt }
          : c
      )
    );
    const selected = this.selectedConversation();
    if (selected?.id === conversationId) {
      this.selectedConversation.set({ ...selected, lastMessage, updatedAt: lastMessage.sentAt });
    }
  }

  /** Reset khi đăng xuất / đổi tài khoản. */
  reset(): void {
    this.pollSeq += 1;
    this.conversations.set([]);
    this.conversationsLoading.set(true);
    this.conversationsError.set('');
    this.closeConversation();
    this.draft.set('');
    this.sending.set(false);
    this.sendError.set('');
  }

  /** userId hiện tại — phân biệt tin của mình/đối phương. */
  currentUserId(): number | null {
    return this.auth.getSession()?.user?.userId ?? null;
  }
}
