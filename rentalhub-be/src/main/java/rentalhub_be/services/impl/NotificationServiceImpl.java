package rentalhub_be.services.impl;

import java.time.LocalDateTime;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.common.util.PageRequestUtils;
import rentalhub_be.config.AuthPrincipal;
import rentalhub_be.dto.notifications.NotificationResponse;
import rentalhub_be.entities.Notification;
import rentalhub_be.entities.User;
import rentalhub_be.mapper.NotificationMapper;
import rentalhub_be.repository.NotificationRepository;
import rentalhub_be.repository.UserRepository;
import rentalhub_be.services.NotificationService;

@Service
public class NotificationServiceImpl implements NotificationService {

    private static final int DEFAULT_PAGE_SIZE = 20;

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final NotificationMapper notificationMapper;

    public NotificationServiceImpl(NotificationRepository notificationRepository,
            UserRepository userRepository, NotificationMapper notificationMapper) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
        this.notificationMapper = notificationMapper;
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> getNotifications(
            AuthPrincipal principal, Pageable pageable) {
        Pageable pageRequest = PageRequestUtils.sanitize(
                pageable, DEFAULT_PAGE_SIZE, PageRequestUtils.desc("createdAt"));
        Page<Notification> notifications =
                notificationRepository.findByUser_IdOrderByCreatedAtDescIdDesc(
                        principal.userId(), pageRequest);
        return PageResponse.of(notifications.map(notificationMapper::toResponse));
    }

    @Override
    @Transactional(readOnly = true)
    public long getUnreadCount(AuthPrincipal principal) {
        return notificationRepository.countByUser_IdAndIsReadFalse(principal.userId());
    }

    @Override
    @Transactional
    public NotificationResponse markAsRead(AuthPrincipal principal, Long notificationId) {
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new AppException(ErrorCode.NOTIFICATION_NOT_FOUND,
                        "Không tìm thấy thông báo.", HttpStatus.NOT_FOUND));

        if (!notification.getUser().getId().equals(principal.userId())) {
            throw new AppException(ErrorCode.NOTIFICATION_FORBIDDEN,
                    "Bạn không có quyền cập nhật thông báo này.", HttpStatus.FORBIDDEN);
        }

        if (!notification.isRead()) {
            notification.setRead(true);
            notification = notificationRepository.save(notification);
        }
        return notificationMapper.toResponse(notification);
    }

    @Override
    @Transactional
    public long markAllAsRead(AuthPrincipal principal) {
        long updated = 0;
        for (Notification notification : notificationRepository
                .findByUser_IdOrderByCreatedAtDescIdDesc(principal.userId(), Pageable.unpaged())) {
            if (!notification.isRead()) {
                notification.setRead(true);
                notificationRepository.save(notification);
                updated++;
            }
        }
        return updated;
    }

    @Override
    @Transactional
    public void notify(Long userId, String type, String message, String relatedType, Long relatedId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND,
                        "Không tìm thấy người dùng.", HttpStatus.NOT_FOUND));

        Notification notification = new Notification();
        notification.setUser(user);
        notification.setType(type);
        notification.setMessage(message);
        notification.setRelatedType(relatedType);
        notification.setRelatedId(relatedId);
        notification.setRead(false);
        notificationRepository.save(notification);
    }
}
