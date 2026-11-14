package rentalhub_be.dto.chat;

import java.time.LocalDateTime;

/** Một tin nhắn trong hội thoại, kèm ngữ cảnh tin đăng của chính tin nhắn đó. */
public record MessageResponse(
        Long id,
        Long conversationId,
        Long senderId,
        String senderName,
        String senderAvatarUrl,
        Long postId,
        String postTitle,
        String postHostelName,
        String postRoomName,
        String content,
        LocalDateTime sentAt) {
}
