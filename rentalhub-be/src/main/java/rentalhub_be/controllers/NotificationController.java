package rentalhub_be.controllers;

import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.common.response.SuccessResponse;
import rentalhub_be.config.AuthPrincipal;
import rentalhub_be.dto.notifications.NotificationResponse;
import rentalhub_be.services.NotificationService;

/**
 * Thông báo trong ứng dụng: danh sách, đếm chưa đọc (badge topbar — FE
 * polling ngắn nên badge cập nhật liền không cần reload), đánh dấu đã đọc.
 */
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    /** Danh sách thông báo của người gọi, mới trước. */
    @GetMapping
    public ResponseEntity<SuccessResponse<PageResponse<NotificationResponse>>> getNotifications(
            Authentication authentication,
            @PageableDefault(size = 20) Pageable pageable) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        PageResponse<NotificationResponse> result =
                notificationService.getNotifications(principal, pageable);
        return ResponseEntity.ok(SuccessResponse.ok("Lấy danh sách thông báo thành công", result));
    }

    /** Số thông báo chưa đọc — FE gọi định kỳ (polling) để cập nhật badge. */
    @GetMapping("/unread-count")
    public ResponseEntity<SuccessResponse<Long>> getUnreadCount(Authentication authentication) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        long count = notificationService.getUnreadCount(principal);
        return ResponseEntity.ok(SuccessResponse.ok("Lấy số thông báo chưa đọc thành công", count));
    }

    /** Đánh dấu một thông báo đã đọc. */
    @PatchMapping("/{id}/read")
    public ResponseEntity<SuccessResponse<NotificationResponse>> markAsRead(
            Authentication authentication,
            @PathVariable Long id) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        NotificationResponse result = notificationService.markAsRead(principal, id);
        return ResponseEntity.ok(SuccessResponse.ok("Đã đánh dấu thông báo là đã đọc", result));
    }

    /** Đánh dấu tất cả thông báo của người gọi đã đọc. */
    @PatchMapping("/read-all")
    public ResponseEntity<SuccessResponse<Long>> markAllAsRead(Authentication authentication) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        long updated = notificationService.markAllAsRead(principal);
        return ResponseEntity.ok(SuccessResponse.ok("Đã đánh dấu tất cả thông báo là đã đọc", updated));
    }
}
