import { PageData } from './paging.model';
/**
 * Hội thoại chat 1-1 giữa người thuê và chủ trọ. `postId`/`postTitle` là ngữ
 * cảnh tin đăng gần nhất; ngữ cảnh từng tin nhắn nằm trên ChatMessage.
 */
export interface Conversation {
  id: number;
  postId: number | null;
  postTitle: string | null;
  roomId: number | null;
  roomName: string | null;
  hostelName: string | null;
  ownerId: number;
  ownerName: string;
  ownerAvatarUrl: string | null;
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
  /** Tin đăng mà tin nhắn này trao đổi — có thể null với dữ liệu cũ. */
  postId: number | null;
  postTitle: string | null;
  /** Nơi ở của tin đăng — giúp dải ngữ cảnh dễ nhận ra khi đổi bài. */
  postHostelName: string | null;
  postRoomName: string | null;
  content: string;
  sentAt: string;
}

export interface CreateConversationPayload {
  postId: number;
}

export interface SendMessagePayload {
  content: string;
  /** Tin đăng đang mở trong cửa sổ chat; bỏ trống để dùng ngữ cảnh gần nhất. */
  postId?: number | null;
}
