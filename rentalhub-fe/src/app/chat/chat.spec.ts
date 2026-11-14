import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, provideRouter } from '@angular/router';
import { of, Subject, throwError } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { ApiSuccess, LoginData } from '../models/auth.model';
import { ChatMessage, Conversation } from '../models/chat.model';
import { PageData } from '../models/paging.model';
import { AuthService } from '../services/auth.service';
import { ChatStateService } from '../services/chat-state.service';
import { HttpService } from '../services/http-service';
import { ChatComponent } from './chat';

describe('ChatComponent', () => {
  const session: LoginData = {
    accessToken: 'access-token',
    refreshToken: 'refresh-token',
    tokenType: 'Bearer',
    expiresIn: 3600,
    refreshExpiresIn: 86400,
    user: {
      accountId: 1,
      userId: 3,
      username: 'renter',
      email: 'renter@example.com',
      fullName: 'Người thuê Test',
      role: 'RENTER',
      avatarUrl: null
    }
  };

  const conversation: Conversation = {
    id: 33,
    postId: 11,
    postTitle: 'Phòng cho thuê giá tốt',
    roomId: 9,
    roomName: 'Phòng 101',
    hostelName: 'Nhà trọ An',
    ownerId: 7,
    ownerName: 'Chủ trọ Test',
    ownerAvatarUrl: null,
    renterId: 3,
    renterName: 'Người thuê Test',
    renterAvatarUrl: null,
    partnerName: 'Chủ trọ Test',
    createdAt: '2026-11-01T10:00:00',
    updatedAt: '2026-11-07T09:00:00',
    lastMessage: {
      id: 55,
      senderId: 7,
      senderName: 'Chủ trọ Test',
      content: 'Phòng còn trống nhé',
      sentAt: '2026-11-07T09:00:00'
    },
    unreadCount: 2
  };

  const message: ChatMessage = {
    id: 55,
    conversationId: 33,
    senderId: 7,
    senderName: 'Chủ trọ Test',
    senderAvatarUrl: null,
    postId: 11,
    postTitle: 'Phòng cho thuê giá tốt',
    postHostelName: 'Nhà trọ An',
    postRoomName: 'Phòng 101',
    content: 'Phòng còn trống nhé',
    sentAt: '2026-11-07T09:00:00'
  };

  let conversationsFn: ReturnType<typeof vi.fn>;
  let chatMessagesFn: ReturnType<typeof vi.fn>;
  let sendChatMessageFn: ReturnType<typeof vi.fn>;
  let markConversationReadFn: ReturnType<typeof vi.fn>;
  let createConversationFn: ReturnType<typeof vi.fn>;
  let postQueryId: string | null;

  function page<T>(content: T[], pageIndex = 0, totalPages = 1): ApiSuccess<PageData<T>> {
    return {
      status: 200,
      code: 'SUCCESS',
      message: 'OK',
      data: {
        content,
        page: pageIndex,
        size: 20,
        totalElements: content.length,
        totalPages
      }
    };
  }

  function createComponent(): ComponentFixture<ChatComponent> {
    const fixture = TestBed.createComponent(ChatComponent);
    fixture.detectChanges();
    return fixture;
  }

  function configure(): void {
    TestBed.configureTestingModule({
      imports: [ChatComponent],
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: { get: () => postQueryId }, paramMap: { get: () => null } } } },
        { provide: HttpService, useValue: {
          conversations: conversationsFn,
          chatMessages: chatMessagesFn,
          sendChatMessage: sendChatMessageFn,
          markConversationRead: markConversationReadFn,
          chatUnreadCount: vi.fn(() => of({ status: 200, code: 'SUCCESS', message: 'OK', data: 0 })),
          createConversation: createConversationFn
        } },
        { provide: AuthService, useValue: { getSession: () => session } }
      ]
    });
  }

  beforeEach(() => {
    conversationsFn = vi.fn(() => of(page([conversation])));
    chatMessagesFn = vi.fn(() => of(page([message])));
    sendChatMessageFn = vi.fn();
    markConversationReadFn = vi.fn(() => of({ status: 200, code: 'SUCCESS', message: 'OK', data: { ...conversation, unreadCount: 0 } }));
    createConversationFn = vi.fn(() => of({ status: 200, code: 'SUCCESS', message: 'OK', data: conversation }));
    postQueryId = null;
    configure();
  });

  afterEach(() => {
    TestBed.resetTestingModule();
    vi.restoreAllMocks();
    vi.useRealTimers();
  });

  it('loads conversation list with unread badge', () => {
    const fixture = createComponent();
    const state = TestBed.inject(ChatStateService);

    expect(state.conversations().length).toBe(1);
    expect(state.conversations()[0].unreadCount).toBe(2);
    expect(state.conversations()[0].partnerName).toBe('Chủ trọ Test');
  });

  it('opens a conversation, loads messages and marks it read', () => {
    const fixture = createComponent();
    const component = fixture.componentInstance;
    const state = TestBed.inject(ChatStateService);

    component.openConversation(conversation);

    expect(state.selectedConversation()?.id).toBe(33);
    expect(state.messages().length).toBe(1);
    expect(markConversationReadFn).toHaveBeenCalledWith(33);
    expect(state.conversations()[0].unreadCount).toBe(0);
  });

  it('keeps the most recently selected conversation when history responses arrive out of order', () => {
    const second: Conversation = {
      ...conversation,
      id: 34,
      postId: 12,
      postTitle: 'Phòng gần trường',
      partnerName: 'Chủ trọ khác'
    };
    const firstHistory = new Subject<ApiSuccess<PageData<ChatMessage>>>();
    const secondHistory = new Subject<ApiSuccess<PageData<ChatMessage>>>();
    chatMessagesFn = vi.fn((id: number) => id === conversation.id ? firstHistory : secondHistory);
    conversationsFn = vi.fn(() => of(page([conversation, second])));
    TestBed.resetTestingModule();
    configure();

    createComponent();
    const state = TestBed.inject(ChatStateService);
    state.openConversation(conversation);
    state.openConversation(second);

    firstHistory.next(page([message]));
    secondHistory.next(page([{ ...message, id: 60, conversationId: second.id, content: 'Tin của hội thoại B' }]));

    expect(state.selectedConversationId()).toBe(second.id);
    expect(state.messages().map((item) => item.conversationId)).toEqual([second.id]);
    expect(state.messages()[0].content).toBe('Tin của hội thoại B');
  });

  it('does not let a poll started for A replace messages after selecting B', () => {
    const second: Conversation = { ...conversation, id: 34, partnerName: 'Chủ trọ B' };
    const stalePoll = new Subject<ApiSuccess<PageData<ChatMessage>>>();
    const messageFromB = { ...message, id: 60, conversationId: second.id, content: 'Tin của B' };
    chatMessagesFn = vi.fn()
      .mockReturnValueOnce(of(page([message])))
      .mockReturnValueOnce(stalePoll)
      .mockReturnValueOnce(of(page([messageFromB])));
    conversationsFn = vi.fn(() => of(page([conversation, second])));
    TestBed.resetTestingModule();
    configure();
    vi.useFakeTimers();

    createComponent();
    const state = TestBed.inject(ChatStateService);
    state.openConversation(conversation);
    vi.advanceTimersByTime(3000);
    state.openConversation(second);
    stalePoll.next(page([{ ...message, id: 57, content: 'Tin poll cũ của A' }]));

    expect(state.selectedConversationId()).toBe(second.id);
    expect(state.messages().map((item) => item.id)).toEqual([60]);
    expect(state.messages()[0].content).toBe('Tin của B');
  });

  it('waits for the initial message load before polling that conversation', () => {
    const initialLoad = new Subject<ApiSuccess<PageData<ChatMessage>>>();
    chatMessagesFn = vi.fn()
      .mockReturnValueOnce(initialLoad)
      .mockReturnValue(of(page([message])));
    TestBed.resetTestingModule();
    configure();
    vi.useFakeTimers();

    createComponent();
    const state = TestBed.inject(ChatStateService);
    state.openConversation(conversation);
    vi.advanceTimersByTime(3000);
    expect(chatMessagesFn).toHaveBeenCalledTimes(1);

    initialLoad.next(page([message]));
    initialLoad.complete();
    vi.advanceTimersByTime(3000);

    expect(chatMessagesFn).toHaveBeenCalledTimes(2);
    expect(state.messages().map((item) => item.id)).toEqual([55]);
  });

  it('merges poll results once and keeps a locally sent message until the server returns it', () => {
    const sent: ChatMessage = { ...message, id: 56, senderId: 3, content: 'Tin vừa gửi' };
    sendChatMessageFn = vi.fn(() => of({ status: 200, code: 'SUCCESS', message: 'OK', data: sent }));
    chatMessagesFn = vi.fn()
      .mockReturnValueOnce(of(page([message])))
      .mockReturnValueOnce(of(page([message])))
      .mockReturnValue(of(page([sent, message])));
    TestBed.resetTestingModule();
    configure();
    vi.useFakeTimers();

    createComponent();
    const state = TestBed.inject(ChatStateService);
    state.openConversation(conversation);
    state.updateDraft('Tin vừa gửi');
    state.sendMessage();
    vi.advanceTimersByTime(3000);

    expect(state.messages().map((item) => item.id)).toEqual([55, 56]);
    expect(state.messages().filter((item) => item.id === 56)).toHaveLength(1);

    vi.advanceTimersByTime(3000);

    expect(state.messages().map((item) => item.id)).toEqual([55, 56]);
    expect(state.messages().filter((item) => item.id === 56)).toHaveLength(1);
  });

  it('sorts the conversation list by latest available activity time', () => {
    const older = { ...conversation, id: 34, updatedAt: '2026-11-01T10:00:00' };
    const newer = { ...conversation, id: 35, updatedAt: null, lastMessage: { ...conversation.lastMessage!, sentAt: '2026-11-08T10:00:00' } };
    conversationsFn = vi.fn(() => of(page([older, newer, conversation])));
    TestBed.resetTestingModule();
    configure();

    createComponent();
    const state = TestBed.inject(ChatStateService);

    expect(state.conversations().map((item) => item.id)).toEqual([35, 33, 34]);
  });

  it('sends a message and appends it to the end of the thread', () => {
    const sent: ChatMessage = {
      ...message,
      id: 56,
      senderId: 3,
      senderName: 'Người thuê Test',
      content: 'Cho mình xem phòng'
    };
    sendChatMessageFn = vi.fn(() => of({ status: 200, code: 'SUCCESS', message: 'OK', data: sent }));
    TestBed.resetTestingModule();
    configure();

    const fixture = createComponent();
    const component = fixture.componentInstance;
    const state = TestBed.inject(ChatStateService);
    component.openConversation(conversation);

    state.draft.set('  Cho mình xem phòng  ');
    component.sendMessage();

    expect(sendChatMessageFn).toHaveBeenCalledWith(33, { content: 'Cho mình xem phòng', postId: 11 });
    // Chat thực tế: tin mới nằm ở cuối khung tin nhắn.
    expect(state.messages()[state.messages().length - 1].id).toBe(56);
    expect(state.draft()).toBe('');
    expect(state.conversations()[0].lastMessage?.content).toBe('Cho mình xem phòng');
  });

  it('preserves a newer draft when a send response arrives later', () => {
    const sentResponse = new Subject<ApiSuccess<ChatMessage>>();
    sendChatMessageFn = vi.fn(() => sentResponse);
    TestBed.resetTestingModule();
    configure();

    createComponent();
    const state = TestBed.inject(ChatStateService);
    state.openConversation(conversation);
    state.updateDraft('Tin đã gửi');
    state.sendMessage();
    state.updateDraft('Bản nháp mới');
    sentResponse.next({ status: 200, code: 'SUCCESS', message: 'OK', data: { ...message, id: 56, senderId: 3, content: 'Tin đã gửi' } });

    expect(state.draft()).toBe('Bản nháp mới');
    expect(state.messages().at(-1)?.id).toBe(56);
  });

  it('updates the sent conversation preview without changing another selected thread or draft', () => {
    const other: Conversation = { ...conversation, id: 34, postId: 12, partnerName: 'Chủ trọ B' };
    const messageFromB = { ...message, id: 60, conversationId: other.id, content: 'Tin của B' };
    const sentResponse = new Subject<ApiSuccess<ChatMessage>>();
    sendChatMessageFn = vi.fn(() => sentResponse);
    chatMessagesFn = vi.fn((id: number) => of(page([id === other.id ? messageFromB : message])));
    conversationsFn = vi.fn(() => of(page([conversation, other])));
    TestBed.resetTestingModule();
    configure();

    createComponent();
    const state = TestBed.inject(ChatStateService);
    state.openConversation(conversation);
    state.updateDraft('Tin gửi từ A');
    state.sendMessage();
    state.openConversation(other);
    state.updateDraft('Bản nháp của B');
    sentResponse.next({
      status: 200,
      code: 'SUCCESS',
      message: 'OK',
      data: { ...message, id: 56, senderId: 3, content: 'Tin gửi từ A' }
    });

    expect(state.selectedConversationId()).toBe(other.id);
    expect(state.draft()).toBe('Bản nháp của B');
    expect(state.messages().map((item) => item.conversationId)).toEqual([other.id]);
    expect(state.conversations().find((item) => item.id === conversation.id)?.lastMessage?.content)
      .toBe('Tin gửi từ A');
  });

  it('keeps the unread count when mark-read fails', () => {
    markConversationReadFn = vi.fn(() => throwError(() => new Error('offline')));
    TestBed.resetTestingModule();
    configure();

    createComponent();
    const state = TestBed.inject(ChatStateService);
    state.openConversation(conversation);

    expect(state.conversations().find((item) => item.id === conversation.id)?.unreadCount).toBe(2);
    expect(state.selectedConversation()?.unreadCount).toBe(2);
  });

  it('retains the draft and reports a recoverable error when a successful send has no message', () => {
    sendChatMessageFn = vi.fn(() => of({ status: 200, code: 'SUCCESS', message: 'OK', data: undefined }));
    TestBed.resetTestingModule();
    configure();

    createComponent();
    const state = TestBed.inject(ChatStateService);
    state.openConversation(conversation);
    state.updateDraft('Tin cần gửi');
    state.sendMessage();

    expect(state.draft()).toBe('Tin cần gửi');
    expect(state.currentSendError()).toContain('Bản nháp vẫn được giữ lại');
    expect(state.messages()).toHaveLength(1);
  });

  it('displays messages oldest first (BE returns newest first)', () => {
    const newer: ChatMessage = { ...message, id: 56, content: 'Tin mới hơn' };
    chatMessagesFn = vi.fn(() => of(page([newer, message])));
    TestBed.resetTestingModule();
    configure();

    const fixture = createComponent();
    const component = fixture.componentInstance;
    const state = TestBed.inject(ChatStateService);
    component.openConversation(conversation);

    // BE trả [mới, cũ] → FE đảo thành [cũ, mới]: cũ trên, mới dưới.
    expect(state.messages()[0].id).toBe(55);
    expect(state.messages()[state.messages().length - 1].id).toBe(56);
  });

  it('keeps valid timestamps ahead of invalid values and preserves stable ties', () => {
    const equalFirst = { ...conversation, id: 34, updatedAt: '2026-11-08T10:00:00' };
    const equalSecond = { ...conversation, id: 35, updatedAt: '2026-11-08T10:00:00' };
    const invalid = { ...conversation, id: 36, updatedAt: 'invalid', createdAt: 'invalid', lastMessage: null };
    conversationsFn = vi.fn(() => of(page([invalid, equalFirst, equalSecond])));
    TestBed.resetTestingModule();
    configure();

    createComponent();

    expect(TestBed.inject(ChatStateService).conversations().map((item) => item.id)).toEqual([34, 35, 36]);
  });

  it('keeps the newest list request when responses arrive out of order', () => {
    const oldResponse = new Subject<ApiSuccess<PageData<Conversation>>>();
    const newResponse = new Subject<ApiSuccess<PageData<Conversation>>>();
    const newerConversation = { ...conversation, id: 34, partnerName: 'Chủ trọ mới' };
    conversationsFn = vi.fn()
      .mockReturnValueOnce(of(page([])))
      .mockReturnValueOnce(oldResponse)
      .mockReturnValueOnce(newResponse);
    TestBed.resetTestingModule();
    configure();

    createComponent();
    const state = TestBed.inject(ChatStateService);
    state.loadConversations();
    state.loadConversations();
    newResponse.next(page([newerConversation]));
    oldResponse.next(page([conversation]));

    expect(state.conversations().map((item) => item.id)).toEqual([34]);
    expect(state.conversationsLoading()).toBe(false);
  });

  it('ignores a stale list poll after a newer explicit list load', () => {
    const stalePoll = new Subject<ApiSuccess<PageData<Conversation>>>();
    const explicitLoad = new Subject<ApiSuccess<PageData<Conversation>>>();
    const newerConversation = { ...conversation, id: 34, partnerName: 'Chủ trọ mới' };
    conversationsFn = vi.fn()
      .mockReturnValueOnce(of(page([conversation])))
      .mockReturnValueOnce(stalePoll)
      .mockReturnValueOnce(explicitLoad);
    TestBed.resetTestingModule();
    configure();
    vi.useFakeTimers();

    createComponent();
    const state = TestBed.inject(ChatStateService);
    vi.advanceTimersByTime(3000);
    state.loadConversations();
    explicitLoad.next(page([newerConversation]));
    stalePoll.next(page([conversation]));

    expect(state.conversations().map((item) => item.id)).toEqual([34]);
  });

  it('filters conversations by partner, post title, and hostel name', () => {
    const second = {
      ...conversation,
      id: 34,
      partnerName: 'Chủ trọ B',
      postTitle: 'Phòng 202',
      hostelName: 'Nhà trọ B'
    };
    conversationsFn = vi.fn(() => of(page([conversation, second])));
    TestBed.resetTestingModule();
    configure();

    const fixture = createComponent();
    const search = fixture.nativeElement.querySelector('input[type="search"]') as HTMLInputElement;
    search.value = 'Phòng 202';
    search.dispatchEvent(new Event('input'));
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelectorAll('.conversation-item')).toHaveLength(1);
    expect(fixture.nativeElement.querySelector('.conversation-partner')?.textContent).toContain('Chủ trọ B');
  });

  it('shows static partner information instead of inferring activity', () => {
    const fixture = createComponent();
    TestBed.inject(ChatStateService).openConversation(conversation);
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('.thread-status')?.textContent).toContain('Chủ trọ');
    expect(fixture.nativeElement.textContent).not.toContain('Hoạt động gần đây');
  });

  it('returns to the conversation list from the narrow-layout back control', () => {
    const fixture = createComponent();
    const state = TestBed.inject(ChatStateService);
    state.openConversation(conversation);
    fixture.detectChanges();

    (fixture.nativeElement.querySelector('.thread-back') as HTMLButtonElement).click();

    expect(state.selectedConversation()).toBeNull();
  });

  it('cancels a late postId open when another conversation is selected', () => {
    const openResponse = new Subject<ApiSuccess<Conversation>>();
    createConversationFn = vi.fn(() => openResponse);
    postQueryId = '11';
    TestBed.resetTestingModule();
    configure();

    createComponent();
    const state = TestBed.inject(ChatStateService);
    state.openConversation(conversation);
    openResponse.next({ status: 200, code: 'SUCCESS', message: 'OK', data: { ...conversation, id: 34 } });

    expect(createConversationFn).toHaveBeenCalledTimes(1);
    expect(createConversationFn).toHaveBeenCalledWith({ postId: 11 });
    expect(state.selectedConversationId()).toBe(33);
  });

  it('retries a failed postId open with the original id and prevents duplicate opens', () => {
    const firstOpen = new Subject<ApiSuccess<Conversation>>();
    const retryOpen = new Subject<ApiSuccess<Conversation>>();
    createConversationFn = vi.fn()
      .mockReturnValueOnce(firstOpen)
      .mockReturnValueOnce(retryOpen);
    postQueryId = '11';
    TestBed.resetTestingModule();
    configure();

    const fixture = createComponent();
    const state = TestBed.inject(ChatStateService);
    state.openByPostId(11);
    expect(createConversationFn).toHaveBeenCalledTimes(1);
    expect(createConversationFn).toHaveBeenCalledWith({ postId: 11 });
    firstOpen.error(new Error('network error'));
    fixture.detectChanges();

    (fixture.nativeElement.querySelector('.post-open-status button') as HTMLButtonElement).click();

    expect(createConversationFn).toHaveBeenCalledTimes(2);
    expect(createConversationFn).toHaveBeenLastCalledWith({ postId: 11 });
    state.openByPostId(11);
    expect(createConversationFn).toHaveBeenCalledTimes(2);
  });

  it('reuses the same conversation when opened from another post of the same owner', () => {
    const otherContext: Conversation = {
      ...conversation,
      postId: 12,
      postTitle: 'Phòng khác cùng chủ trọ'
    };
    TestBed.resetTestingModule();
    configure();

    createComponent();
    const state = TestBed.inject(ChatStateService);
    state.openConversation(conversation);
    const historyCalls = chatMessagesFn.mock.calls.length;

    state.openConversation(otherContext, true);

    expect(state.selectedConversationId()).toBe(conversation.id);
    expect(state.selectedConversation()?.postId).toBe(12);
    expect(chatMessagesFn.mock.calls.length).toBe(historyCalls);
    expect(state.postContextNotice()?.postTitle).toBe('Phòng khác cùng chủ trọ');
  });

  it('shows a clear notice when the conversation switches to another post and lets the user dismiss it', () => {
    const otherContext: Conversation = {
      ...conversation,
      postId: 12,
      postTitle: 'Phòng khác cùng chủ trọ',
      hostelName: 'Nhà trọ B',
      roomName: 'Phòng 202'
    };
    TestBed.resetTestingModule();
    configure();

    const fixture = createComponent();
    const state = TestBed.inject(ChatStateService);
    state.openConversation(conversation);
    state.openConversation(otherContext, true);
    fixture.detectChanges();

    const notice = fixture.nativeElement.querySelector('.post-context-notice') as HTMLElement | null;
    expect(notice?.textContent).toContain('Đã chuyển sang tin đăng');
    expect(notice?.textContent).toContain('Phòng khác cùng chủ trọ');
    expect(notice?.textContent).toContain('Chủ trọ Test');
    expect(notice?.textContent).toContain('Nhà trọ B · Phòng 202');
    expect(notice?.textContent).toContain('lịch sử tin nhắn được giữ nguyên');

    state.dismissPostContextNotice();
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('.post-context-notice')).toBeNull();
  });

  it('labels each post context section in the message thread', () => {
    const fixture = createComponent();
    const component = fixture.componentInstance;
    const state = TestBed.inject(ChatStateService);
    const first: ChatMessage = { ...message, id: 50, postId: 11 };
    const switched: ChatMessage = {
      ...message,
      id: 51,
      postId: 12,
      postTitle: 'Phòng khác cùng chủ trọ',
      postHostelName: 'Nhà trọ B',
      postRoomName: 'Phòng 202'
    };
    state.messages.set([first, switched]);

    expect(component.postContextChanged(0, first)).toBe(true);
    expect(component.postContextLabel(0, first)).toBe('Tin đăng được nhắc đến');
    expect(component.postContextChanged(1, switched)).toBe(true);
    expect(component.postContextLabel(1, switched)).toBe('Đã chuyển sang tin đăng khác');
    expect(component.messagePostLocation(switched)).toBe('Nhà trọ B · Phòng 202');
  });

  it('shows error state when conversations fail to load', () => {
    conversationsFn = vi.fn(() => throwError(() => new Error('boom')));
    TestBed.resetTestingModule();
    configure();

    const fixture = createComponent();
    const state = TestBed.inject(ChatStateService);
    expect(state.conversationsError()).toBeTruthy();
  });

  it('retries loading conversations after an initial error', () => {
    conversationsFn = vi.fn()
      .mockReturnValueOnce(throwError(() => new Error('boom')))
      .mockReturnValueOnce(of(page([conversation])));
    TestBed.resetTestingModule();
    configure();

    createComponent();
    const state = TestBed.inject(ChatStateService);
    expect(state.conversationsError()).toBeTruthy();

    state.retryConversations();

    expect(state.conversationsError()).toBe('');
    expect(state.conversations()).toHaveLength(1);
  });

  it('navigates to the post page when clicking the listing context bar', () => {
    const fixture = createComponent();
    const component = fixture.componentInstance;
    const router = TestBed.inject(Router);
    const navigateSpy = vi.spyOn(router, 'navigate').mockResolvedValue(true);

    component.openListing(conversation);

    expect(navigateSpy).toHaveBeenCalledWith(['/posts', 11]);
  });
});
