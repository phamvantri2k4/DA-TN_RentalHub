import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { ApiSuccess, LoginData } from '../models/auth.model';
import { ChatMessage, Conversation } from '../models/chat.model';
import { PageData } from '../models/paging.model';
import { AuthService } from '../services/auth.service';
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
    content: 'Phòng còn trống nhé',
    sentAt: '2026-11-07T09:00:00'
  };

  let conversationsFn: ReturnType<typeof vi.fn>;
  let chatMessagesFn: ReturnType<typeof vi.fn>;
  let sendChatMessageFn: ReturnType<typeof vi.fn>;
  let markConversationReadFn: ReturnType<typeof vi.fn>;

  function page<T>(content: T[]): ApiSuccess<PageData<T>> {
    return {
      status: 200,
      code: 'SUCCESS',
      message: 'OK',
      data: {
        content,
        page: 0,
        size: 20,
        totalElements: content.length,
        totalPages: 1
      }
    };
  }

  function createComponent(): ComponentFixture<ChatComponent> {
    const fixture = TestBed.createComponent(ChatComponent);
    fixture.detectChanges();
    return fixture;
  }

  beforeEach(() => {
    conversationsFn = vi.fn(() => of(page([conversation])));
    chatMessagesFn = vi.fn(() => of(page([message])));
    sendChatMessageFn = vi.fn();
    markConversationReadFn = vi.fn(() => of({ status: 200, code: 'SUCCESS', message: 'OK', data: { ...conversation, unreadCount: 0 } }));
    TestBed.configureTestingModule({
      imports: [ChatComponent],
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        { provide: HttpService, useValue: {
          conversations: conversationsFn,
          chatMessages: chatMessagesFn,
          sendChatMessage: sendChatMessageFn,
          markConversationRead: markConversationReadFn,
          createConversation: vi.fn(() => of({ status: 200, code: 'SUCCESS', message: 'OK', data: conversation }))
        } },
        { provide: AuthService, useValue: { getSession: () => session } }
      ]
    });
  });

  afterEach(() => {
    TestBed.resetTestingModule();
    vi.restoreAllMocks();
  });

  it('loads conversation list with unread badge', () => {
    const fixture = createComponent();
    const component = fixture.componentInstance;

    expect(component.conversations.length).toBe(1);
    expect(component.conversations[0].unreadCount).toBe(2);
    expect(component.conversations[0].partnerName).toBe('Chủ trọ Test');
  });

  it('opens a conversation, loads messages and marks it read', () => {
    const fixture = createComponent();
    const component = fixture.componentInstance;

    component.openConversation(conversation);

    expect(component.selectedConversation?.id).toBe(33);
    expect(component.messages.length).toBe(1);
    expect(markConversationReadFn).toHaveBeenCalledWith(33);
    expect(conversation.unreadCount).toBe(0);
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
    TestBed.configureTestingModule({
      imports: [ChatComponent],
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        { provide: HttpService, useValue: {
          conversations: conversationsFn,
          chatMessages: chatMessagesFn,
          sendChatMessage: sendChatMessageFn,
          markConversationRead: markConversationReadFn,
          createConversation: vi.fn()
        } },
        { provide: AuthService, useValue: { getSession: () => session } }
      ]
    });

    const fixture = createComponent();
    const component = fixture.componentInstance;
    component.openConversation(conversation);

    component.draft = '  Cho mình xem phòng  ';
    component.sendMessage();

    expect(sendChatMessageFn).toHaveBeenCalledWith(33, { content: 'Cho mình xem phòng' });
    // Chat thực tế: tin mới nằm ở cuối khung tin nhắn.
    expect(component.messages[component.messages.length - 1].id).toBe(56);
    expect(component.draft).toBe('');
    expect(conversation.lastMessage?.content).toBe('Cho mình xem phòng');
  });

  it('displays messages oldest first (BE returns newest first)', () => {
    const newer: ChatMessage = { ...message, id: 56, content: 'Tin mới hơn' };
    chatMessagesFn = vi.fn(() => of(page([newer, message])));
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      imports: [ChatComponent],
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        { provide: HttpService, useValue: {
          conversations: conversationsFn,
          chatMessages: chatMessagesFn,
          sendChatMessage: sendChatMessageFn,
          markConversationRead: markConversationReadFn,
          createConversation: vi.fn()
        } },
        { provide: AuthService, useValue: { getSession: () => session } }
      ]
    });

    const fixture = createComponent();
    const component = fixture.componentInstance;
    component.openConversation(conversation);

    // BE trả [mới, cũ] → FE đảo thành [cũ, mới]: cũ trên, mới dưới.
    expect(component.messages[0].id).toBe(55);
    expect(component.messages[component.messages.length - 1].id).toBe(56);
  });

  it('shows error state when conversations fail to load', () => {
    conversationsFn = vi.fn(() => throwError(() => new Error('boom')));
    TestBed.overrideProvider(HttpService, { useValue: {
      conversations: conversationsFn,
      chatMessages: chatMessagesFn,
      sendChatMessage: sendChatMessageFn,
      markConversationRead: markConversationReadFn,
      createConversation: vi.fn()
    } });

    const fixture = createComponent();
    expect(fixture.componentInstance.conversationsError).toBeTruthy();
  });
});
