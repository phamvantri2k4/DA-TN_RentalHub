import { PageData } from './paging.model';
/** Hội thoại chat giữa người thuê và chủ trọ quanh một tin đăng. */
export interface Conversation {
  id: number;
  postId: number;
  postTitle: string;
  roomId: number;
  roomName: string;
  hostelName: string;
  ownerId: number;
  ownerName: string;
  renterId: number;
  renterName: string;
  renterAvatarUrl: string | null;
  /** Tên phía đối diện theo góc nhìn người đang xem. */
  partnerName: string;
  createdAt: string;
  updatedAt: string | null;
  lastMessage: LastMessagePreview | null;
  unreadCount: number;
}

/** Xem trước tin nhắn cuối trong danh sách hội thoại. */
export interface LastMessagePreview {
  id: number;
  senderId: number;
  senderName: string;
  content: string;
  sentAt: string;
}

/** Một tin nhắn trong hội thoại. */
export interface ChatMessage {
  id: number;
  conversationId: number;
  senderId: number;
  senderName: string;
  senderAvatarUrl: string | null;
  content: string;
  sentAt: string;
}

export interface CreateConversationPayload {
  postId: number;
}

export interface SendMessagePayload {
  content: string;
}
