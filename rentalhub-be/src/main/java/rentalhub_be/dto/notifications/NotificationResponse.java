package rentalhub_be.dto.notifications;

import java.time.LocalDateTime;

/** Thông báo trong danh sách của người dùng. */
public record NotificationResponse(
        Long id,
        String type,
        String message,
        String relatedType,
        Long relatedId,
        boolean read,
        LocalDateTime createdAt) {
}
