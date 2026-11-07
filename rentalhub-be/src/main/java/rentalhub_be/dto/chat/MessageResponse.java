package rentalhub_be.dto.chat;

import java.time.LocalDateTime;

/** Một tin nhắn trong hội thoại. */
public record MessageResponse(
        Long id,
        Long conversationId,
        Long senderId,
        String senderName,
        String senderAvatarUrl,
        String content,
        LocalDateTime sentAt) {
}
