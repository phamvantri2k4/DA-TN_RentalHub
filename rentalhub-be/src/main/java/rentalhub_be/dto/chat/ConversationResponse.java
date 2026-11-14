package rentalhub_be.dto.chat;

import java.time.LocalDateTime;

/**
 * Hội thoại trong danh sách và sau khi tạo/mở: tin đăng làm chủ đề, người
 * thuê, người đối diện theo góc nhìn người gọi, tin nhắn cuối và số tin chưa đọc.
 */
public record ConversationResponse(
        Long id,
        Long postId,
        String postTitle,
        Long roomId,
        String roomName,
        String hostelName,
        Long ownerId,
        String ownerName,
        String ownerAvatarUrl,
        Long renterId,
        String renterName,
        String renterAvatarUrl,
        String partnerName,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        LastMessagePreview lastMessage,
        long unreadCount) {

    /** Xem trước tin nhắn cuối trong danh sách hội thoại; null khi chưa có tin. */
    public record LastMessagePreview(
            Long id,
            Long senderId,
            String senderName,
            String content,
            LocalDateTime sentAt) {
    }
}
