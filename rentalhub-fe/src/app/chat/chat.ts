import {
  AfterViewChecked,
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  Input,
  OnDestroy,
  OnInit,
  ViewChild,
  effect,
  inject
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';

import { UserProfile } from '../models/auth.model';
import { Conversation } from '../models/chat.model';
import { AuthService } from '../services/auth.service';
import { ChatStateService } from '../services/chat-state.service';
import { formatDate, formatDateTimeText } from '../utils/display/date-format';

/**
 * Trang chat đầy đủ: hai card glassmorphism (danh sách hội thoại + khung chat)
 * dùng chung toàn bộ dữ liệu với Floating Chat Widget qua ChatStateService.
 * Khi `compact = true` (widget nhúng), ẩn header trang và co giãn theo panel.
 */
@Component({
  selector: 'app-chat',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule],
  templateUrl: './chat.html',
  styleUrls: ['./chat.css']
})
export class ChatComponent implements OnInit, OnDestroy, AfterViewChecked {
  readonly state = inject(ChatStateService);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);

  /** Nhúng trong cửa sổ widget nổi: ẩn header trang, co giãn theo panel. */
  @Input() compact = false;

  role: UserProfile['role'] = 'RENTER';

  /** Ô tìm kiếm hội thoại (lọc client-side trên danh sách đã tải). */
  search = '';

  /** Cuộn xuống đáy khung tin nhắn khi có tin mới. */
  @ViewChild('threadMessagesEl') private threadMessagesEl?: ElementRef<HTMLElement>;
  private shouldScrollToBottom = false;

  constructor() {
    // Polling dùng chung chạy một nơi (service) — trang này chỉ đảm bảo nó chạy.
    this.state.ensurePolling();

    // Có tin mới vừa về → cuộn xuống đáy (effect: signal zoneless tự theo dõi).
    effect(() => {
      if (this.state.hasNewMessages()) {
        this.shouldScrollToBottom = true;
      }
    });
  }

  ngOnInit(): void {
    this.role = this.auth.getSession()?.user?.role ?? 'RENTER';

    if (this.state.conversations().length === 0) {
      this.state.loadConversations();
    }

    // Vào từ nút "Nhắn tin" trên tin đăng: tự mở hội thoại của postId đó.
    // Chỉ trang /chat xử lý — bản compact trong widget không đọc query URL.
    if (!this.compact && this.role === 'RENTER') {
      const postId = Number(this.route.snapshot.queryParamMap.get('postId'));
      if (Number.isInteger(postId) && postId > 0) {
        this.state.openByPostId(postId);
      }
    }
  }

  ngOnDestroy(): void {
    // Không dừng polling: widget và các trang khác vẫn cần dữ liệu đồng bộ.
  }

  /** Sau mỗi lần render: cuộn xuống đáy nếu có tin mới. */
  ngAfterViewChecked(): void {
    if (this.shouldScrollToBottom && this.threadMessagesEl) {
      this.shouldScrollToBottom = false;
      this.state.acknowledgeNewMessages();
      const el = this.threadMessagesEl.nativeElement;
      el.scrollTop = el.scrollHeight;
    }
  }

  get filteredConversations(): Conversation[] {
    const keyword = this.search.trim().toLowerCase();
    const conversations = this.state.conversations();
    if (!keyword) return conversations;
    return conversations.filter(
      (c) =>
        c.partnerName.toLowerCase().includes(keyword) ||
        c.postTitle.toLowerCase().includes(keyword) ||
        c.hostelName.toLowerCase().includes(keyword)
    );
  }

  openConversation(conversation: Conversation): void {
    this.state.openConversation(conversation);
  }

  backToList(): void {
    this.state.closeConversation();
  }

  sendMessage(): void {
    this.state.sendMessage();
  }

  /** Nhấn Enter trong ô nhập để gửi (Shift+Enter vẫn xuống dòng nếu cần). */
  onComposerKeydown(event: KeyboardEvent): void {
    if (event.key === 'Enter' && !event.shiftKey) {
      event.preventDefault();
      this.sendMessage();
    }
  }

  /** Click bài đăng trong hội thoại → mở trang bài đăng riêng. */
  openListing(conversation: Conversation): void {
    if (!conversation.postId) return;
    this.router.navigate(['/posts', conversation.postId]);
  }

  lastMessageText(conversation: Conversation): string {
    return conversation.lastMessage?.content ?? 'Chưa có tin nhắn';
  }

  lastMessageTime(conversation: Conversation): string {
    return conversation.lastMessage ? formatDateTimeText(conversation.lastMessage.sentAt) : '';
  }

  messageTime(message: { sentAt: string }): string {
    return formatDateTimeText(message.sentAt);
  }

  /** Giờ ngắn trong bubble: "14:05". */
  messageClock(message: { sentAt: string }): string {
    const date = message.sentAt ? new Date(message.sentAt) : null;
    if (!date || Number.isNaN(date.getTime())) return '';
    return `${date.getHours().toString().padStart(2, '0')}:${date
      .getMinutes()
      .toString()
      .padStart(2, '0')}`;
  }

  /**
   * Nhãn ngăn cách theo ngày — hiện khi khác ngày với tin phía trước:
   * "Hôm nay, 08/11/2026", "Hôm qua, 07/11/2026", "05/11/2026".
   */
  dateSeparator(index: number, message: { sentAt: string }): string {
    const date = message.sentAt ? new Date(message.sentAt) : null;
    if (!date || Number.isNaN(date.getTime())) return '';

    if (index > 0) {
      const prev = this.state.messages()[index - 1];
      const prevDate = prev?.sentAt ? new Date(prev.sentAt) : null;
      if (prevDate && !Number.isNaN(prevDate.getTime()) && this.dayKey(prevDate) === this.dayKey(date)) {
        return '';
      }
    }

    const today = new Date();
    const yesterday = new Date(today);
    yesterday.setDate(today.getDate() - 1);

    if (this.dayKey(date) === this.dayKey(today)) return `Hôm nay, ${formatDate(message.sentAt)}`;
    if (this.dayKey(date) === this.dayKey(yesterday)) return `Hôm qua, ${formatDate(message.sentAt)}`;
    return formatDate(message.sentAt);
  }

  private dayKey(date: Date): string {
    return `${date.getFullYear()}-${date.getMonth()}-${date.getDate()}`;
  }

  isMine(message: { senderId: number }): boolean {
    return message.senderId === this.state.currentUserId();
  }

  /** Chữ cái đầu tên đối phương — làm avatar khi không có ảnh. */
  partnerInitial(conversation: Conversation): string {
    return conversation.partnerName?.trim().charAt(0).toUpperCase() || '?';
  }

  /** Ảnh avatar đối phương: owner xem → avatar người thuê; renter xem → model không có avatar chủ trọ, fallback chữ cái. */
  partnerAvatarUrl(conversation: Conversation): string | null {
    return this.role === 'OWNER' ? (conversation.renterAvatarUrl ?? null) : null;
  }

  goHome(): void {
    this.router.navigate(['/']);
  }

  trackConversation(_index: number, conversation: Conversation): number {
    return conversation.id;
  }

  trackMessage(_index: number, message: { id: number }): number {
    return message.id;
  }
}
