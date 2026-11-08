package rentalhub_be.mapper;

import org.springframework.stereotype.Component;
import rentalhub_be.dto.notifications.NotificationResponse;
import rentalhub_be.entities.Notification;

/** Chuyển đổi thông báo sang DTO. */
@Component
public class NotificationMapper {

    public NotificationResponse toResponse(Notification notification) {
        return new NotificationResponse(
                notification.getId(),
                notification.getType(),
                notification.getMessage(),
                notification.getRelatedType(),
                notification.getRelatedId(),
                notification.isRead(),
                notification.getCreatedAt());
    }
}
