package rentalhub_be.services.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.HttpStatus;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.config.AuthPrincipal;
import rentalhub_be.entities.Notification;
import rentalhub_be.entities.User;
import rentalhub_be.mapper.NotificationMapper;
import rentalhub_be.repository.NotificationRepository;
import rentalhub_be.repository.UserRepository;

class NotificationServiceImplTest {

    private static final Long USER_ID = 3L;
    private static final Long NOTIFICATION_ID = 55L;

    private NotificationRepository notificationRepository;
    private UserRepository userRepository;
    private NotificationServiceImpl notificationService;
    private AuthPrincipal principal;
    private User user;

    @BeforeEach
    void setUp() {
        notificationRepository = mock(NotificationRepository.class);
        userRepository = mock(UserRepository.class);
        notificationService = new NotificationServiceImpl(
                notificationRepository, userRepository, new NotificationMapper());
        principal = new AuthPrincipal(100L, USER_ID, "renter", "r@t.vn", "Người thuê Test", "RENTER");

        user = mock(User.class);
        when(user.getId()).thenReturn(USER_ID);
    }

    private Notification notification(boolean read) {
        Notification notification = new Notification();
        notification.setId(NOTIFICATION_ID);
        notification.setUser(user);
        notification.setType("REPORT_ACCEPTED");
        notification.setMessage("Báo cáo đã được chấp nhận.");
        notification.setRelatedType("POST");
        notification.setRelatedId(11L);
        notification.setRead(read);
        return notification;
    }

    @Test
    void getNotifications_returnsPage() {
        when(notificationRepository.findByUser_IdOrderByCreatedAtDescIdDesc(
                eq(USER_ID), any()))
                .thenReturn(new PageImpl<>(List.of(notification(false))));

        var result = notificationService.getNotifications(principal, org.springframework.data.domain.PageRequest.of(0, 20));

        assertEquals(1, result.content().size());
        assertEquals("REPORT_ACCEPTED", result.content().get(0).type());
    }

    @Test
    void getUnreadCount_countsUnreadOnly() {
        when(notificationRepository.countByUser_IdAndIsReadFalse(USER_ID)).thenReturn(4L);

        assertEquals(4L, notificationService.getUnreadCount(principal));
    }

    @Test
    void markAsRead_flagsNotification() {
        Notification unread = notification(false);
        when(notificationRepository.findById(NOTIFICATION_ID)).thenReturn(Optional.of(unread));
        when(notificationRepository.save(any(Notification.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var response = notificationService.markAsRead(principal, NOTIFICATION_ID);

        assertTrue(unread.isRead());
        assertTrue(response.read());
    }

    @Test
    void markAsRead_forbiddenForOtherUsersNotification() {
        User otherUser = mock(User.class);
        when(otherUser.getId()).thenReturn(99L);
        Notification otherNotification = notification(false);
        otherNotification.setUser(otherUser);
        when(notificationRepository.findById(NOTIFICATION_ID)).thenReturn(Optional.of(otherNotification));

        AppException exception = assertThrows(AppException.class,
                () -> notificationService.markAsRead(principal, NOTIFICATION_ID));

        assertEquals(ErrorCode.NOTIFICATION_FORBIDDEN, exception.getErrorCode());
    }

    @Test
    void markAsRead_notFound() {
        when(notificationRepository.findById(NOTIFICATION_ID)).thenReturn(Optional.empty());

        AppException exception = assertThrows(AppException.class,
                () -> notificationService.markAsRead(principal, NOTIFICATION_ID));

        assertEquals(ErrorCode.NOTIFICATION_NOT_FOUND, exception.getErrorCode());
        assertEquals(HttpStatus.NOT_FOUND, exception.getHttpStatus());
    }

    @Test
    void markAllAsRead_savesAllUnread() {
        Notification unread1 = notification(false);
        Notification unread2 = notification(false);
        unread2.setId(56L);
        when(notificationRepository.findByUser_IdOrderByCreatedAtDescIdDesc(eq(USER_ID), any()))
                .thenReturn(new PageImpl<>(List.of(unread1, unread2)));

        long updated = notificationService.markAllAsRead(principal);

        assertEquals(2, updated);
        assertTrue(unread1.isRead());
        assertTrue(unread2.isRead());
        verify(notificationRepository).save(unread1);
        verify(notificationRepository).save(unread2);
    }

    @Test
    void notify_createsUnreadNotification() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(notificationRepository.save(any(Notification.class))).thenAnswer(invocation -> invocation.getArgument(0));

        notificationService.notify(USER_ID, "POST_HIDDEN", "Tin bị ẩn", "POST", 11L);

        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository).save(captor.capture());
        assertEquals("POST_HIDDEN", captor.getValue().getType());
        assertEquals(USER_ID, captor.getValue().getUser().getId());
    }
}
