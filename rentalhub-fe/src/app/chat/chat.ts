import { ChangeDetectorRef, Component, OnDestroy, OnInit } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { Subject, interval, takeUntil } from 'rxjs';

import { ApiSuccess, UserProfile } from '../models/auth.model';
import { ChatMessage, Conversation } from '../models/chat.model';
import { PageData } from '../models/paging.model';
import { AuthService } from '../services/auth.service';
import { HttpService } from '../services/http-service';
import { formatDateTimeText } from '../utils/display/date-format';
import { formatRoomPrice } from '../utils/display/room-display';
import { describeLoadError } from '../utils/http/api-error';

/** Kích thước trang khi tải hội thoại và tin nhắn. */
const PAGE_SIZE = 20;
/** Chu kỳ polling danh sách hội thoại — badge unread cập nhật không cần reload. */
const POLL_INTERVAL_MS = 6000;

@Component({
  selector: 'app-chat',
  imports: [FormsModule],
  templateUrl: './chat.html',
  styleUrls: ['./chat.css']
})
export class ChatComponent implements OnInit, OnDestroy {
  role: UserProfile['role'] = 'RENTER';

  conversations: Conversation[] = [];
  conversationsLoading = true;
  conversationsError = '';

  selectedConversation: Conversation | null = null;
  messages: ChatMessage[] = [];
  messagesLoading = false;
  messagesError = '';

  draft = '';
  sending = false;
  sendError = '';

  private destroy$ = new Subject<void>();
  private pollSeq = 0;

  constructor(
    private http: HttpService,
    private auth: AuthService,
    private route: ActivatedRoute,
    private router: Router,
    private cdr: ChangeDetectorRef
  ) {}

  ngOnInit(): void {
    const session = this.auth.getSession();
    this.role = session?.user?.role ?? 'RENTER';

    // Vào từ nút "Nhắn tin" trên tin đăng: tự mở hội thoại của postId đó.
    const postId = Number(this.route.snapshot.queryParamMap.get('postId'));
    if (Number.isInteger(postId) && postId > 0 && this.role === 'RENTER') {
      this.openByPostId(postId);
    }

    this.loadConversations();

    // Polling nhẹ: tin nhắn mới và badge chưa đọc tự cập nhật không cần reload page.
    interval(POLL_INTERVAL_MS)
      .pipe(takeUntil(this.destroy$))
      .subscribe(() => this.refreshQuietly());
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  openConversation(conversation: Conversation): void {
    if (this.selectedConversation?.id === conversation.id) return;

    this.selectedConversation = conversation;
    this.messages = [];
    this.messagesError = '';
    this.sendError = '';
    this.loadMessages();
    this.markRead(conversation);
  }

  backToList(): void {
    this.selectedConversation = null;
    this.messages = [];
    this.cdr.markForCheck();
  }

  sendMessage(): void {
    const conversation = this.selectedConversation;
    const content = this.draft.trim();
    if (!conversation || !content || this.sending) return;

    this.sending = true;
    this.sendError = '';
    this.cdr.markForCheck();

    this.http.sendChatMessage(conversation.id, { content }).subscribe({
      next: (res: ApiSuccess<ChatMessage>) => {
        this.sending = false;
        this.draft = '';
        if (res.data) {
          this.messages = [res.data, ...this.messages];
          conversation.lastMessage = {
            id: res.data.id,
            senderId: res.data.senderId,
            senderName: res.data.senderName,
            content: res.data.content,
            sentAt: res.data.sentAt
          };
          conversation.updatedAt = res.data.sentAt;
        }
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.sending = false;
        this.sendError = describeLoadError(err, 'Không thể gửi tin nhắn.');
        this.cdr.markForCheck();
      }
    });
  }

  lastMessageText(conversation: Conversation): string {
    return conversation.lastMessage?.content ?? 'Chưa có tin nhắn';
  }

  lastMessageTime(conversation: Conversation): string {
    return conversation.lastMessage ? formatDateTimeText(conversation.lastMessage.sentAt) : '';
  }

  messageTime(message: ChatMessage): string {
    return formatDateTimeText(message.sentAt);
  }

  isMine(message: ChatMessage): boolean {
    return message.senderId === this.auth.getSession()?.user?.userId;
  }

  goHome(): void {
    this.router.navigate(['/']);
  }

  trackConversation(_index: number, conversation: Conversation): number {
    return conversation.id;
  }

  trackMessage(_index: number, message: ChatMessage): number {
    return message.id;
  }

  /** Tạo/nhận hội thoại cho một tin đăng rồi mở ngay khung tin nhắn. */
  private openByPostId(postId: number): void {
    this.http.createConversation({ postId }).subscribe({
      next: (res: ApiSuccess<Conversation>) => {
        if (res.data) this.openConversation(res.data);
      },
      error: (err: HttpErrorResponse) => {
        // Không chặn trang: vẫn hiển thị danh sách hội thoại kèm toast-style lỗi.
        this.conversationsError = describeLoadError(err, 'Không thể mở hội thoại cho tin đăng này.');
        this.cdr.markForCheck();
      }
    });
  }

  private loadConversations(): void {
    this.conversationsLoading = true;
    this.conversationsError = '';
    this.cdr.markForCheck();

    this.http.conversations(0, PAGE_SIZE).subscribe({
      next: (res: ApiSuccess<PageData<Conversation>>) => {
        this.conversations = res.data?.content ?? [];
        this.conversationsLoading = false;
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.conversationsLoading = false;
        this.conversationsError = describeLoadError(err, 'Không thể tải danh sách hội thoại.');
        this.cdr.markForCheck();
      }
    });
  }

  /** Polling: làm mới danh sách + hội thoại đang mở mà không làm gián đoạn UI. */
  private refreshQuietly(): void {
    const seq = ++this.pollSeq;
    this.http.conversations(0, PAGE_SIZE).subscribe({
      next: (res: ApiSuccess<PageData<Conversation>>) => {
        if (seq !== this.pollSeq) return;
        const fresh = res.data?.content ?? [];
        this.conversations = fresh;
        if (this.selectedConversation) {
          const updated = fresh.find((c) => c.id === this.selectedConversation!.id);
          if (updated) this.selectedConversation = updated;
        }
        this.cdr.markForCheck();
      },
      error: () => {
        // Polling lỗi tạm thời bỏ qua — lần sau sẽ thử lại.
      }
    });

    if (this.selectedConversation) {
      const conversationId = this.selectedConversation.id;
      this.http.chatMessages(conversationId, 0, PAGE_SIZE).subscribe({
        next: (res: ApiSuccess<PageData<ChatMessage>>) => {
          if (seq !== this.pollSeq) return;
          if (this.selectedConversation?.id === conversationId) {
            this.messages = res.data?.content ?? [];
            this.cdr.markForCheck();
          }
        },
        error: () => {
          // Bỏ qua lỗi polling — giữ nguyên tin nhắn hiện tại.
        }
      });
    }
  }

  private loadMessages(): void {
    const conversation = this.selectedConversation;
    if (!conversation) return;

    this.messagesLoading = true;
    this.cdr.markForCheck();

    this.http.chatMessages(conversation.id, 0, PAGE_SIZE).subscribe({
      next: (res: ApiSuccess<PageData<ChatMessage>>) => {
        if (this.selectedConversation?.id !== conversation.id) return;
        this.messages = res.data?.content ?? [];
        this.messagesLoading = false;
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        if (this.selectedConversation?.id !== conversation.id) return;
        this.messagesLoading = false;
        this.messagesError = describeLoadError(err, 'Không thể tải lịch sử tin nhắn.');
        this.cdr.markForCheck();
      }
    });
  }

  private markRead(conversation: Conversation): void {
    this.http.markConversationRead(conversation.id).subscribe({
      next: () => {
        conversation.unreadCount = 0;
        this.cdr.markForCheck();
      },
      error: () => {
        // Đánh dấu đã đọc lỗi thì giữ nguyên badge — lần polling sau thử lại.
      }
    });
  }
}
