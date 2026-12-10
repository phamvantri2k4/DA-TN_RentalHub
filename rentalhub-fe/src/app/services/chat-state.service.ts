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

const PAGE_SIZE = 20;
const POLL_INTERVAL_MS = 3000;

export type ChatScrollReason = 'initial' | 'sent' | 'incoming';

export interface ChatScrollIntent {
  reason: ChatScrollReason;
  nonce: number;
}

/** Thông báo khi hội thoại đang mở được mở lại từ một tin đăng khác. */
export interface PostContextNotice {
  postTitle: string;
  postLocation: string | null;
  partnerName: string;
}

/** Shared chat state for the full page and compact widget. */
@Injectable({ providedIn: 'root' })
export class ChatStateService implements OnDestroy {
  private readonly http = inject(HttpService);
  private readonly auth = inject(AuthService);
  private readonly chatBadge = inject(ChatBadgeService);
  private readonly destroy$ = new Subject<void>();

  readonly conversations = signal<Conversation[]>([]);
  readonly conversationsLoading = signal(true);
  readonly conversationsError = signal('');
  readonly selectedConversation = signal<Conversation | null>(null);
  readonly messages = signal<ChatMessage[]>([]);
  readonly messagesLoading = signal(false);
  readonly messagesError = signal('');
  readonly draft = signal('');
  readonly sending = signal(false);
  readonly sendError = signal('');
  readonly postOpenPending = signal(false);
  readonly postOpenError = signal('');
  readonly postOpenPostId = signal<number | null>(null);
  /** Yêu cầu cuộn của component; tách khỏi dữ liệu để không cuộn sai lúc. */
  readonly scrollIntent = signal<ChatScrollIntent | null>(null);
  /** Có tin mới về khi người dùng đang xem tin cũ — hiện nút "Tin nhắn mới". */
  readonly unseenIncoming = signal(false);
  /** Hội thoại đang mở vừa được mở từ tin đăng khác — hiện thông báo dễ hiểu. */
  readonly postContextNotice = signal<PostContextNotice | null>(null);
  readonly selectedConversationId = computed(() => this.selectedConversation()?.id ?? null);
  private readonly sendingConversationIds = signal<ReadonlySet<number>>(new Set());
  readonly isSendingCurrent = computed(() => {
    const id = this.selectedConversationId();
    return id !== null && this.sendingConversationIds().has(id);
  });
  private readonly sendErrors = signal<ReadonlyMap<number, string>>(new Map());
  readonly currentSendError = computed(() => {
    const id = this.selectedConversationId();
    return id === null ? '' : this.sendErrors().get(id) ?? '';
  });

  private listGeneration = 0;
  private pollListGeneration = 0;
  private pollMessageGeneration = 0;
  private messageGeneration = 0;
  private selectionGeneration = 0;
  private postOpenGeneration = 0;
  private readonly markReadGeneration = new Map<number, number>();
  private readonly draftsByConversation = new Map<number, string>();
  private readonly draftRevisions = new Map<number, number>();
  private readonly locallySentMessages = new Map<number, ChatMessage[]>();
  private readonly markReadInFlight = new Set<number>();
  private pollStarted = false;
  private pollListInFlight = false;
  private pollMessagesInFlight = false;
  private scrollNonce = 0;

  ensurePolling(): void {
    if (this.pollStarted) return;
    this.pollStarted = true;
    interval(POLL_INTERVAL_MS).pipe(takeUntil(this.destroy$)).subscribe(() => {
      if (!document.hidden) this.refreshQuietly();
    });
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  loadConversations(): void {
    const generation = ++this.listGeneration;
    this.conversationsLoading.set(true);
    this.conversationsError.set('');

    this.http.conversations(0, PAGE_SIZE).subscribe({
      next: (res: ApiSuccess<PageData<Conversation>>) => {
        if (generation !== this.listGeneration) return;
        this.conversations.set(this.mergeConversationSnapshot(res.data?.content ?? []));
        this.updateSelectedFromList();
        this.conversationsLoading.set(false);
      },
      error: (err: HttpErrorResponse) => {
        if (generation !== this.listGeneration) return;
        this.conversationsLoading.set(false);
        this.conversationsError.set(describeLoadError(err, 'Không thể tải danh sách hội thoại.'));
      }
    });
  }

  openConversation(conversation: Conversation, fromPostIntent = false): void {
    if (!fromPostIntent) this.cancelPostOpenIntent();
    const current = this.selectedConversation();
    if (current?.id === conversation.id) {
      // Cùng hội thoại nhưng mở từ tin đăng khác: chỉ đổi thanh ngữ cảnh,
      // không tải lại lịch sử và không tạo hội thoại mới.
      if (fromPostIntent) {
        const contextChanged = conversation.postId !== null
          && conversation.postId !== current.postId;
        this.selectedConversation.set(conversation);
        this.conversations.update((list) =>
          list.map((item) => (item.id === conversation.id ? conversation : item))
        );
        if (contextChanged) {
          this.postContextNotice.set({
            postTitle: conversation.postTitle ?? 'Tin đăng mới',
            postLocation: this.conversationLocation(conversation),
            partnerName: conversation.partnerName
          });
        }
        this.requestScroll('initial');
      }
      return;
    }

    this.postContextNotice.set(null);
    this.persistCurrentDraft();
    this.selectionGeneration += 1;
    this.messageGeneration += 1;
    this.selectedConversation.set(conversation);
    this.addConversationIfMissing(conversation);
    this.messages.set([]);
    this.messagesError.set('');
    this.clearSendError();
    this.draft.set(this.draftsByConversation.get(conversation.id) ?? '');
    this.syncSendingSignal();
    this.loadMessages(conversation);
    this.markRead(conversation);
  }

  closeConversation(): void {
    this.persistCurrentDraft();
    this.selectionGeneration += 1;
    this.messageGeneration += 1;
    this.selectedConversation.set(null);
    this.postContextNotice.set(null);
    this.messages.set([]);
    this.messagesLoading.set(false);
    this.messagesError.set('');
    this.unseenIncoming.set(false);
    this.scrollIntent.set(null);
    this.clearSendError();
    this.draft.set('');
    this.syncSendingSignal();
  }

  updateDraft(value: string): void {
    this.draft.set(value);
    const conversationId = this.selectedConversationId();
    if (conversationId !== null) {
      this.draftsByConversation.set(conversationId, value);
      const revision = (this.draftRevisions.get(conversationId) ?? 0) + 1;
      this.draftRevisions.set(conversationId, revision);
    }
  }

  sendMessage(): boolean {
    const conversation = this.selectedConversation();
    const submittedDraft = this.draft();
    const content = submittedDraft.trim();
    if (!conversation || !content || this.sendingConversationIds().has(conversation.id)) return false;

    const revision = this.draftRevisions.get(conversation.id) ?? 0;
    const conversationId = conversation.id;
    this.sendingConversationIds.update((ids) => new Set(ids).add(conversation.id));
    this.syncSendingSignal();
    this.setSendError(conversation.id, '');

    this.http.sendChatMessage(conversationId, { content, postId: conversation.postId }).subscribe({
      next: (res: ApiSuccess<ChatMessage>) => {
        this.removeSending(conversationId);
        const sent = res.data;
        if (!this.isValidSentMessage(sent, conversationId)) {
          if (this.selectedConversationId() === conversationId) {
            this.setSendError(conversationId, 'Không nhận được nội dung tin nhắn đã gửi. Bản nháp vẫn được giữ lại.');
          }
          return;
        }

        this.rememberSentMessage(sent);
        if (this.selectedConversationId() === conversationId) {
          this.mergeMessages([sent]);
          this.requestScroll('sent');
        }
        this.applyLastMessage(conversation, {
          id: sent.id,
          senderId: sent.senderId,
          senderName: sent.senderName,
          content: sent.content,
          sentAt: sent.sentAt
        });

        // Người dùng đã gửi tin trong ngữ cảnh mới → không cần giữ thông báo nữa.
        if (this.selectedConversationId() === conversationId) {
          this.postContextNotice.set(null);
        }

        if (
          this.selectedConversationId() === conversationId &&
          (this.draftRevisions.get(conversationId) ?? 0) === revision &&
          this.draft() === submittedDraft
        ) {
          this.draft.set('');
          this.draftsByConversation.delete(conversationId);
          this.draftRevisions.set(conversationId, revision + 1);
        }
      },
      error: (err: HttpErrorResponse) => {
        this.removeSending(conversationId);
        this.setSendError(conversationId, describeLoadError(err, 'Không thể gửi tin nhắn.'));
      }
    });
    return true;
  }

  clearSendError(): void {
    const conversationId = this.selectedConversationId();
    if (conversationId === null) {
      this.sendError.set('');
      return;
    }
    this.setSendError(conversationId, '');
  }

  openByPostId(postId: number, onDone?: () => void): void {
    if (this.postOpenPending() && this.postOpenPostId() === postId) return;
    const generation = ++this.postOpenGeneration;
    const selection = this.selectionGeneration;
    this.postContextNotice.set(null);
    this.postOpenPostId.set(postId);
    this.postOpenPending.set(true);
    this.postOpenError.set('');

    this.http.createConversation({ postId }).subscribe({
      next: (res: ApiSuccess<Conversation>) => {
        if (generation !== this.postOpenGeneration) return;
        this.postOpenPending.set(false);
        if (!res.data) {
          this.postOpenError.set('Không nhận được hội thoại cho tin đăng này. Hãy thử lại.');
          return;
        }
        if (selection !== this.selectionGeneration) return;
        this.postOpenPostId.set(null);
        this.postOpenError.set('');
        this.openConversation(res.data, true);
        onDone?.();
      },
      error: (err: HttpErrorResponse) => {
        if (generation !== this.postOpenGeneration) return;
        this.postOpenPending.set(false);
        this.postOpenError.set(describeLoadError(err, 'Không thể mở hội thoại cho tin đăng này.'));
      }
    });
  }

  retryOpenByPostId(): void {
    const postId = this.postOpenPostId();
    if (postId !== null) this.openByPostId(postId);
  }

  retryConversations(): void {
    this.loadConversations();
  }

  retryMessages(): void {
    const conversation = this.selectedConversation();
    if (conversation) this.loadMessages(conversation);
  }

  /** Component gọi sau khi đã cuộn tới đáy để tắt nút "Tin nhắn mới". */
  clearUnseenIncoming(): void {
    this.unseenIncoming.set(false);
  }

  /** Người dùng đóng thông báo đổi ngữ cảnh tin đăng. */
  dismissPostContextNotice(): void {
    this.postContextNotice.set(null);
  }

  reset(): void {
    this.listGeneration += 1;
    this.messageGeneration += 1;
    this.selectionGeneration += 1;
    this.postOpenGeneration += 1;
    this.conversations.set([]);
    this.conversationsLoading.set(true);
    this.conversationsError.set('');
    this.closeConversation();
    this.draftsByConversation.clear();
    this.draftRevisions.clear();
    this.locallySentMessages.clear();
    this.markReadInFlight.clear();
    this.draft.set('');
    this.sendingConversationIds.set(new Set());
    this.sending.set(false);
    this.sendErrors.set(new Map());
    this.sendError.set('');
    this.postOpenPending.set(false);
    this.postOpenError.set('');
    this.postOpenPostId.set(null);
    this.postContextNotice.set(null);
    this.unseenIncoming.set(false);
    this.scrollIntent.set(null);
  }

  currentUserId(): number | null {
    return this.auth.getSession()?.user?.userId ?? null;
  }

  private refreshQuietly(): void {
    const listGeneration = this.listGeneration;
    if (!this.conversationsLoading() && !this.pollListInFlight) {
      this.pollListInFlight = true;
      const listPollGeneration = ++this.pollListGeneration;
      this.http.conversations(0, PAGE_SIZE).subscribe({
        next: (res: ApiSuccess<PageData<Conversation>>) => {
          if (listGeneration !== this.listGeneration || listPollGeneration !== this.pollListGeneration) return;
          const fresh = res.data?.content ?? [];
          this.conversations.set(this.mergeConversationSnapshot(fresh));
          this.updateSelectedFromList();
        },
        error: () => { this.pollListInFlight = false; },
        complete: () => { this.pollListInFlight = false; }
      });
    }

    const selected = this.selectedConversation();
    const selection = this.selectionGeneration;
    if (!selected || this.messagesLoading() || this.pollMessagesInFlight) return;
    this.pollMessagesInFlight = true;
    const messageGeneration = this.messageGeneration;
    const pollMessageGeneration = ++this.pollMessageGeneration;
    const conversationId = selected.id;
    this.http.chatMessages(conversationId, 0, PAGE_SIZE).subscribe({
      next: (res: ApiSuccess<PageData<ChatMessage>>) => {
        if (pollMessageGeneration !== this.pollMessageGeneration || messageGeneration !== this.messageGeneration || selection !== this.selectionGeneration || this.selectedConversationId() !== conversationId || this.messagesLoading()) return;
        const incoming = this.withLocalSentMessages(conversationId, (res.data?.content ?? []).slice().reverse());
        const previousIds = new Set(this.messages().map((message) => message.id));
        this.mergeMessages(incoming);
        const hasNew = this.messages().some((message) => !previousIds.has(message.id));
        if (hasNew) {
          this.unseenIncoming.set(true);
          this.requestScroll('incoming');
        }
      },
      error: () => { this.pollMessagesInFlight = false; },
      complete: () => { this.pollMessagesInFlight = false; }
    });
  }

  private loadMessages(conversation: Conversation): void {
    const generation = ++this.messageGeneration;
    const selection = this.selectionGeneration;
    this.messagesLoading.set(true);
    this.messagesError.set('');
    this.unseenIncoming.set(false);

    this.http.chatMessages(conversation.id, 0, PAGE_SIZE).subscribe({
      next: (res: ApiSuccess<PageData<ChatMessage>>) => {
        if (generation !== this.messageGeneration || selection !== this.selectionGeneration || this.selectedConversationId() !== conversation.id) return;
        const page = res.data;
        const incoming = this.withLocalSentMessages(conversation.id, (page?.content ?? []).slice().reverse());
        this.messages.set(this.sortMessages(incoming));
        this.messagesLoading.set(false);
        // Mở hội thoại luôn đưa người dùng tới tin mới nhất (đáy khung chat).
        this.requestScroll('initial');
      },
      error: (err: HttpErrorResponse) => {
        if (generation !== this.messageGeneration || selection !== this.selectionGeneration || this.selectedConversationId() !== conversation.id) return;
        this.messagesLoading.set(false);
        this.messagesError.set(describeLoadError(err, 'Không thể tải lịch sử tin nhắn.'));
      }
    });
  }

  private requestScroll(reason: ChatScrollReason): void {
    this.scrollIntent.set({ reason, nonce: ++this.scrollNonce });
  }

  private markRead(conversation: Conversation): void {
    if (this.markReadInFlight.has(conversation.id)) return;
    this.markReadInFlight.add(conversation.id);
    const generation = (this.markReadGeneration.get(conversation.id) ?? 0) + 1;
    this.markReadGeneration.set(conversation.id, generation);
    this.http.markConversationRead(conversation.id).subscribe({
      next: () => {
        this.markReadInFlight.delete(conversation.id);
        if (this.markReadGeneration.get(conversation.id) !== generation) return;
        this.conversations.update((list) => list.map((item) => item.id === conversation.id ? { ...item, unreadCount: 0 } : item));
        const selected = this.selectedConversation();
        if (selected?.id === conversation.id) this.selectedConversation.set({ ...selected, unreadCount: 0 });
        this.chatBadge.refresh();
      },
      error: () => { this.markReadInFlight.delete(conversation.id); }
    });
  }

  private applyLastMessage(conversation: Conversation, lastMessage: NonNullable<Conversation['lastMessage']>): void {
    const conversationId = conversation.id;
    const selected = this.selectedConversation();
    this.conversations.update((list) => {
      const found = list.some((item) => item.id === conversationId);
      const updated = list.map((item) => item.id === conversationId
        ? { ...item, lastMessage, updatedAt: lastMessage.sentAt }
        : item);
      if (!found) updated.push({ ...conversation, lastMessage, updatedAt: lastMessage.sentAt });
      return this.sortConversations(updated);
    });
    if (selected?.id === conversationId) this.selectedConversation.set({ ...selected, lastMessage, updatedAt: lastMessage.sentAt });
  }

  private cancelPostOpenIntent(): void {
    if (this.postOpenPostId() === null) return;
    this.postOpenGeneration += 1;
    this.postOpenPostId.set(null);
    this.postOpenPending.set(false);
    this.postOpenError.set('');
  }

  private updateSelectedFromList(): void {
    const selected = this.selectedConversation();
    if (!selected) return;
    const updated = this.conversations().find((item) => item.id === selected.id);
    if (updated) {
      this.selectedConversation.set(updated);
      if (updated.unreadCount > 0) this.markRead(updated);
    }
  }

  private addConversationIfMissing(conversation: Conversation): void {
    this.conversations.update((list) => {
      if (list.some((item) => item.id === conversation.id)) return list;
      return this.sortConversations([...list, conversation]);
    });
  }

  private persistCurrentDraft(): void {
    const id = this.selectedConversationId();
    if (id === null) return;
    if (this.draft()) this.draftsByConversation.set(id, this.draft());
    else this.draftsByConversation.delete(id);
  }

  private removeSending(conversationId: number): void {
    this.sendingConversationIds.update((ids) => {
      const next = new Set(ids);
      next.delete(conversationId);
      return next;
    });
    this.syncSendingSignal();
  }

  private syncSendingSignal(): void {
    const id = this.selectedConversationId();
    this.sending.set(id !== null && this.sendingConversationIds().has(id));
  }

  private setSendError(conversationId: number, error: string): void {
    this.sendErrors.update((errors) => {
      const next = new Map(errors);
      if (error) next.set(conversationId, error);
      else next.delete(conversationId);
      return next;
    });
    this.sendError.set(this.currentSendError());
  }

  private mergeConversationSnapshot(fresh: Conversation[]): Conversation[] {
    const current = this.conversations();
    const currentById = new Map(current.map((item) => [item.id, item]));
    const merged = fresh.map((remote) => {
      const local = currentById.get(remote.id);
      if (!local) return remote;
      const localActivity = this.activityTime(local);
      const remoteActivity = this.activityTime(remote);
      const localIsNewer = localActivity !== null && (remoteActivity === null || localActivity >= remoteActivity);
      return localIsNewer
        ? { ...remote, lastMessage: local.lastMessage, updatedAt: local.updatedAt, unreadCount: remote.unreadCount }
        : remote;
    });
    const selected = this.selectedConversation();
    if (selected && !merged.some((item) => item.id === selected.id)) merged.push(selected);
    return this.sortConversations(merged);
  }

  private sortConversations(conversations: Conversation[]): Conversation[] {
    return conversations
      .map((conversation, index) => ({ conversation, index, activity: this.activityTime(conversation) }))
      .sort((a, b) => {
        if (a.activity === null && b.activity !== null) return 1;
        if (a.activity !== null && b.activity === null) return -1;
        if (a.activity !== null && b.activity !== null && a.activity !== b.activity) return b.activity - a.activity;
        return a.index - b.index;
      })
      .map(({ conversation }) => conversation);
  }

  private activityTime(conversation: Conversation): number | null {
    for (const value of [conversation.updatedAt, conversation.lastMessage?.sentAt, conversation.createdAt]) {
      if (!value) continue;
      const time = new Date(value).getTime();
      if (!Number.isNaN(time)) return time;
    }
    return null;
  }

  /** "Nhà trọ · Phòng" của tin đăng đang mở — dùng cho thông báo đổi ngữ cảnh. */
  private conversationLocation(conversation: Conversation): string | null {
    const parts = [conversation.hostelName, conversation.roomName].filter(
      (part): part is string => !!part
    );
    return parts.length ? parts.join(' · ') : null;
  }

  private mergeMessages(incoming: ChatMessage[]): void {
    const byId = new Map(this.messages().map((message) => [message.id, message]));
    for (const message of incoming) byId.set(message.id, message);
    this.messages.set(this.sortMessages([...byId.values()]));
  }

  private rememberSentMessage(message: ChatMessage): void {
    const messages = this.locallySentMessages.get(message.conversationId) ?? [];
    const byId = new Map(messages.map((item) => [item.id, item]));
    byId.set(message.id, message);
    this.locallySentMessages.set(message.conversationId, this.sortMessages([...byId.values()]).slice(-PAGE_SIZE));
  }

  private withLocalSentMessages(conversationId: number, incoming: ChatMessage[]): ChatMessage[] {
    const incomingIds = new Set(incoming.map((message) => message.id));
    const local = this.locallySentMessages.get(conversationId) ?? [];
    const pending = local.filter((message) => !incomingIds.has(message.id));
    if (pending.length) this.locallySentMessages.set(conversationId, pending);
    else this.locallySentMessages.delete(conversationId);
    return [...incoming, ...pending];
  }

  private sortMessages(messages: ChatMessage[]): ChatMessage[] {
    const byId = new Map<number, ChatMessage>();
    for (const message of messages) byId.set(message.id, message);
    return [...byId.values()].sort((a, b) => {
      const aTime = new Date(a.sentAt).getTime();
      const bTime = new Date(b.sentAt).getTime();
      const aValid = !Number.isNaN(aTime);
      const bValid = !Number.isNaN(bTime);
      if (!aValid && bValid) return 1;
      if (aValid && !bValid) return -1;
      if (aValid && bValid && aTime !== bTime) return aTime - bTime;
      return a.id - b.id;
    });
  }

  private isValidSentMessage(message: ChatMessage | null | undefined, conversationId: number): message is ChatMessage {
    return !!message && Number.isFinite(message.id) && message.conversationId === conversationId &&
      typeof message.content === 'string' && !!message.sentAt && Number.isFinite(message.senderId);
  }
}
