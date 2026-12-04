import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  Injector,
  Input,
  OnDestroy,
  OnInit,
  ViewChild,
  afterNextRender,
  effect,
  inject,
  runInInjectionContext
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';

import { UserProfile } from '../models/auth.model';
import { ChatMessage, Conversation } from '../models/chat.model';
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
export class ChatComponent implements OnInit, OnDestroy {
  readonly state = inject(ChatStateService);
  private readonly injector = inject(Injector);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);

  /** Nhúng trong cửa sổ widget nổi: ẩn header trang, co giãn theo panel. */
  @Input() compact = false;

  role: UserProfile['role'] = 'RENTER';

  /** Ô tìm kiếm hội thoại (lọc client-side trên danh sách đã tải). */
  search = '';

  @ViewChild('threadMessagesEl') private threadMessagesEl?: ElementRef<HTMLElement>;
  @ViewChild('composerEl') private composerEl?: ElementRef<HTMLTextAreaElement>;

  /** Người dùng đang ở gần đáy khung chat (để quyết định có tự cuộn hay không). */
  private nearBottom = true;

  constructor() {
    // Polling dùng chung chạy một nơi (service) — trang này chỉ đảm bảo nó chạy.
    this.state.ensurePolling();

    // Mở hội thoại/gửi tin → luôn cuộn xuống đáy. Tin mới về khi đang xem
    // tin cũ → giữ nguyên vị trí và để người dùng bấm "Tin nhắn mới".
    // (effect chạy trước render nên dùng afterNextRender để DOM đã cập nhật.)
    effect(() => {
      const intent = this.state.scrollIntent();
      if (!intent) return;
      runInInjectionContext(this.injector, () => afterNextRender(() => {
        const el = this.threadMessagesEl?.nativeElement;
        if (!el) return;
        if (intent.reason === 'incoming' && !this.nearBottom) return;
        el.scrollTop = el.scrollHeight;
        this.nearBottom = true;
        this.state.clearUnseenIncoming();
      }));
    });

    effect(() => {
      this.state.draft();
      runInInjectionContext(this.injector, () => afterNextRender(() => {
        const composer = this.composerEl?.nativeElement;
        if (composer) this.resizeComposer(composer);
      }));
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

  get filteredConversations(): Conversation[] {
    const keyword = this.search.trim().toLowerCase();
    const conversations = this.state.conversations();
    if (!keyword) return conversations;
    return conversations.filter(
      (c) =>
        c.partnerName.toLowerCase().includes(keyword) ||
        (c.postTitle ?? '').toLowerCase().includes(keyword) ||
        (c.hostelName ?? '').toLowerCase().includes(keyword)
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

  private threadScrollRafPending = false;

  /** Cuộn khung tin nhắn; gần đáy thì tự tắt nút "Tin nhắn mới". */
  onThreadScroll(event: Event): void {
    if (this.threadScrollRafPending) return;
    this.threadScrollRafPending = true;
    requestAnimationFrame(() => {
      this.threadScrollRafPending = false;
      const el = event.target as HTMLElement | null;
      if (!el) return;
      const distance = el.scrollHeight - el.scrollTop - el.clientHeight;
      this.nearBottom = distance < 96;
      if (this.nearBottom && this.state.unseenIncoming()) {
        this.state.clearUnseenIncoming();
      }
    });
  }

  scrollToLatest(): void {
    const el = this.threadMessagesEl?.nativeElement;
    if (el) el.scrollTop = el.scrollHeight;
    this.nearBottom = true;
    this.state.clearUnseenIncoming();
  }

  onDraftChange(value: string, composer: HTMLTextAreaElement): void {
    this.state.updateDraft(value);
    this.resizeComposer(composer);
  }

  resizeComposer(composer: HTMLTextAreaElement): void {
    composer.style.height = 'auto';
    const lineHeight = Number.parseFloat(getComputedStyle(composer).lineHeight) || 22;
    const maxHeight = lineHeight * 5;
    composer.style.height = `${Math.min(composer.scrollHeight, maxHeight)}px`;
    composer.style.overflowY = composer.scrollHeight > maxHeight ? 'auto' : 'hidden';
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

  /** Tin nhắn đầu tiên của một ngữ cảnh tin đăng mới → hiện dải ngăn cách. */
  postContextChanged(index: number, message: ChatMessage): boolean {
    if (!message.postId) return false;
    if (index === 0) return true;
    const previous = this.state.messages()[index - 1];
    return !previous || previous.postId !== message.postId;
  }

  messagePostTitle(message: ChatMessage): string {
    return message.postTitle ?? 'Tin đăng';
  }

  /** Nhãn giải thích dải ngữ cảnh: tin đầu tiên hay tin đã đổi sang bài khác. */
  postContextLabel(index: number, message: ChatMessage): string {
    if (index === 0) return 'Tin đăng được nhắc đến';
    const previous = this.state.messages()[index - 1];
    return previous?.postId ? 'Đã chuyển sang tin đăng khác' : 'Tin đăng được nhắc đến';
  }

  /** "Nhà trọ · Phòng" của tin đăng gắn với tin nhắn (nếu BE trả về). */
  messagePostLocation(message: ChatMessage): string {
    return [message.postHostelName, message.postRoomName]
      .filter((part): part is string => !!part)
      .join(' · ');
  }

  /** Kiểm tra tin nhắn có phải tin đầu tiên trong cụm tin của cùng người gửi */
  isFirstInGroup(index: number, message: ChatMessage): boolean {
    if (index === 0) return true;
    const prev = this.state.messages()[index - 1];
    if (!prev) return true;
    if (prev.senderId !== message.senderId) return true;
    if (this.dateSeparator(index, message)) return true;
    if (this.postContextChanged(index, message)) return true;
    return false;
  }

  /** Kiểm tra tin nhắn có phải tin cuối cùng trong cụm tin của cùng người gửi (để hiện avatar ở đáy cụm) */
  isLastInGroup(index: number, message: ChatMessage): boolean {
    const messages = this.state.messages();
    if (index === messages.length - 1) return true;
    const next = messages[index + 1];
    if (!next) return true;
    if (next.senderId !== message.senderId) return true;
    if (this.dateSeparator(index + 1, next)) return true;
    if (this.postContextChanged(index + 1, next)) return true;
    return false;
  }

  openMessagePost(message: ChatMessage): void {
    if (message.postId) this.router.navigate(['/posts', message.postId]);
  }

  lastMessageText(conversation: Conversation): string {
    return conversation.lastMessage?.content ?? 'Chưa có tin nhắn';
  }

  lastMessageTime(conversation: Conversation): string {
    const iso = conversation.lastMessage?.sentAt;
    if (!iso) return '';
    const date = new Date(iso);
    if (Number.isNaN(date.getTime())) return '';
    const today = new Date();
    const isToday =
      date.getDate() === today.getDate() &&
      date.getMonth() === today.getMonth() &&
      date.getFullYear() === today.getFullYear();
    if (isToday) {
      return `${date.getHours().toString().padStart(2, '0')}:${date.getMinutes().toString().padStart(2, '0')}`;
    }
    const yesterday = new Date(today);
    yesterday.setDate(today.getDate() - 1);
    const isYesterday =
      date.getDate() === yesterday.getDate() &&
      date.getMonth() === yesterday.getMonth() &&
      date.getFullYear() === yesterday.getFullYear();
    if (isYesterday) {
      return 'Hôm qua';
    }
    const pad = (v: number) => v.toString().padStart(2, '0');
    if (date.getFullYear() === today.getFullYear()) {
      return `${pad(date.getDate())}/${pad(date.getMonth() + 1)}`;
    }
    return `${pad(date.getDate())}/${pad(date.getMonth() + 1)}/${date.getFullYear()}`;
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

  /** Ảnh avatar đối phương theo góc nhìn: owner xem renter, renter xem owner. */
  partnerAvatarUrl(conversation: Conversation): string | null {
    return this.role === 'OWNER'
      ? (conversation.renterAvatarUrl ?? null)
      : (conversation.ownerAvatarUrl ?? null);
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
