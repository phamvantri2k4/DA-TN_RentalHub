package rentalhub_be.services;

import org.springframework.data.domain.Pageable;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.config.AuthPrincipal;
import rentalhub_be.dto.chat.ConversationResponse;
import rentalhub_be.dto.chat.CreateConversationRequest;
import rentalhub_be.dto.chat.MessageResponse;
import rentalhub_be.dto.chat.SendMessageRequest;

/** Chat giữa người thuê và chủ trọ quanh một tin đăng. */
public interface ChatService {

    /**
     * Người thuê mở hội thoại cho một tin đăng: trả về hội thoại đã có hoặc
     * tạo mới (mỗi cặp tin đăng + người thuê là duy nhất). Chủ trọ không tự mở.
     */
    ConversationResponse createOrGetConversation(AuthPrincipal principal, CreateConversationRequest request);

    /** Danh sách hội thoại của người gọi (owner theo tin đăng, renter theo hội thoại). */
    PageResponse<ConversationResponse> getConversations(AuthPrincipal principal, Pageable pageable);

    /** Lịch sử tin nhắn của một hội thoại mà người gọi tham gia, mới nhất trước. */
    PageResponse<MessageResponse> getMessages(AuthPrincipal principal, Long conversationId, Pageable pageable);

    /** Gửi tin nhắn vào hội thoại; chỉ người tham gia được gửi. */
    MessageResponse sendMessage(AuthPrincipal principal, Long conversationId, SendMessageRequest request);

    /**
     * Đánh dấu hội thoại đã đọc cho phía của người gọi (cập nhật mốc LastReadAt
     * tương ứng) — dùng khi mở hội thoại.
     */
    ConversationResponse markConversationRead(AuthPrincipal principal, Long conversationId);

    /**
     * Tổng số tin nhắn chưa đọc của người gọi trên mọi hội thoại — dùng cho
     * badge trên mục "Tin nhắn" của menu.
     */
    long getUnreadCount(AuthPrincipal principal);
}
