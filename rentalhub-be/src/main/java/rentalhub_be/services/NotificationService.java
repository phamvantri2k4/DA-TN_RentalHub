package rentalhub_be.services;

import org.springframework.data.domain.Pageable;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.config.AuthPrincipal;
import rentalhub_be.dto.notifications.NotificationResponse;

/**
 * Thông báo trong ứng dụng: xem danh sách, đếm chưa đọc cho badge (polling),
 * đánh dấu đã read. Việc tạo thông báo do các luồng khác gọi qua
 * {@link #notify}.
 */
public interface NotificationService {

    /** Danh sách thông báo của người gọi, mới trước. */
    PageResponse<NotificationResponse> getNotifications(AuthPrincipal principal, Pageable pageable);

    /** Số thông báo chưa đọc của người gọi — badge topbar cập nhật không cần reload. */
    long getUnreadCount(AuthPrincipal principal);

    /** Đánh dấu một thông báo đã đọc. */
    NotificationResponse markAsRead(AuthPrincipal principal, Long notificationId);

    /** Đánh dấu tất cả thông báo của người gọi đã đọc. */
    long markAllAsRead(AuthPrincipal principal);

    /**
     * Tạo thông báo trong ứng dụng cho một người dùng (type, message,
     * relatedType/relatedId để FE điều hướng).
     */
    void notify(Long userId, String type, String message, String relatedType, Long relatedId);
}
