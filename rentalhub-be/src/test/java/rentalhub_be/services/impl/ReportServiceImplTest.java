package rentalhub_be.services.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.config.AuthPrincipal;
import rentalhub_be.dto.reports.CreateReportRequest;
import rentalhub_be.dto.reports.ReportResponse;
import rentalhub_be.dto.reports.ReviewReportRequest;
import rentalhub_be.entities.Hostel;
import rentalhub_be.entities.Post;
import rentalhub_be.entities.PostReport;
import rentalhub_be.entities.Room;
import rentalhub_be.entities.User;
import rentalhub_be.mapper.PostMapper;
import rentalhub_be.mapper.ReportMapper;
import rentalhub_be.repository.PostReportRepository;
import rentalhub_be.repository.PostRepository;
import rentalhub_be.repository.UserRepository;
import rentalhub_be.services.NotificationEmailService;
import rentalhub_be.services.NotificationService;

class ReportServiceImplTest {

    private static final Long RENTER_ID = 3L;
    private static final Long OWNER_ID = 7L;
    private static final Long ADMIN_ID = 1L;
    private static final Long POST_ID = 11L;
    private static final Long REPORT_ID = 33L;

    private PostReportRepository postReportRepository;
    private PostRepository postRepository;
    private UserRepository userRepository;
    private NotificationService notificationService;
    private NotificationEmailService notificationEmailService;
    private ReportServiceImpl reportService;

    private User owner;
    private User renter;
    private Post post;
    private PostReport report;
    private AuthPrincipal renterPrincipal;
    private AuthPrincipal adminPrincipal;

    @BeforeEach
    void setUp() {
        postReportRepository = mock(PostReportRepository.class);
        postRepository = mock(PostRepository.class);
        userRepository = mock(UserRepository.class);
        notificationService = mock(NotificationService.class);
        notificationEmailService = mock(NotificationEmailService.class);
        reportService = new ReportServiceImpl(
                postReportRepository, postRepository, userRepository,
                new ReportMapper(), new PostMapper(),
                notificationService, notificationEmailService);

        owner = mock(User.class);
        when(owner.getId()).thenReturn(OWNER_ID);
        when(owner.getFullName()).thenReturn("Chủ trọ Test");
        when(owner.getEmail()).thenReturn("owner@test.vn");

        renter = mock(User.class);
        when(renter.getId()).thenReturn(RENTER_ID);
        when(renter.getFullName()).thenReturn("Người thuê Test");
        when(renter.getEmail()).thenReturn("renter@test.vn");

        Hostel hostel = mock(Hostel.class);
        when(hostel.getName()).thenReturn("Nhà trọ Test");
        when(hostel.getOwner()).thenReturn(owner);

        Room room = mock(Room.class);
        when(room.getId()).thenReturn(9L);
        when(room.getName()).thenReturn("Phòng 101");
        when(room.getHostel()).thenReturn(hostel);

        post = mock(Post.class);
        when(post.getId()).thenReturn(POST_ID);
        when(post.getTitle()).thenReturn("Phòng cho thuê giá tốt");
        when(post.getRoom()).thenReturn(room);

        report = mock(PostReport.class);
        when(report.getId()).thenReturn(REPORT_ID);
        when(report.getPost()).thenReturn(post);
        when(report.getReporter()).thenReturn(renter);
        when(report.getReason()).thenReturn("Spam");
        when(report.getDescription()).thenReturn("Tin lừa đảo");
        when(report.getStatus()).thenReturn("PENDING");
        when(report.getReviewedBy()).thenReturn(null);

        renterPrincipal = new AuthPrincipal(100L, RENTER_ID, "renter", "r@t.vn", "Người thuê Test", "RENTER");
        adminPrincipal = new AuthPrincipal(101L, ADMIN_ID, "admin", "a@t.vn", "Admin", "ADMIN");
    }

    @Test
    void createReport_savesPendingReport() {
        when(postRepository.findWithRelationsById(POST_ID)).thenReturn(Optional.of(post));
        when(postReportRepository.existsByPost_IdAndReporter_Id(POST_ID, RENTER_ID)).thenReturn(false);
        when(userRepository.findById(RENTER_ID)).thenReturn(Optional.of(renter));
        when(postReportRepository.saveAndFlush(any(PostReport.class))).thenAnswer(invocation -> {
            PostReport saved = invocation.getArgument(0);
            saved.setId(REPORT_ID);
            return saved;
        });

        ReportResponse response = reportService.createReport(
                renterPrincipal, POST_ID, new CreateReportRequest("Spam", "Tin lừa đảo"));

        assertEquals(REPORT_ID, response.id());
        assertEquals("PENDING", response.status());
        assertEquals("Spam", response.reason());
    }

    @Test
    void createReport_forbiddenForOwnListing() {
        when(postRepository.findWithRelationsById(POST_ID)).thenReturn(Optional.of(post));

        AuthPrincipal ownerPrincipal = new AuthPrincipal(
                102L, OWNER_ID, "owner", "o@t.vn", "Chủ trọ Test", "RENTER");

        AppException exception = assertThrows(AppException.class,
                () -> reportService.createReport(ownerPrincipal, POST_ID, new CreateReportRequest("Spam", null)));

        assertEquals(ErrorCode.REPORT_FORBIDDEN, exception.getErrorCode());
        verify(postReportRepository, never()).saveAndFlush(any(PostReport.class));
    }

    @Test
    void createReport_rejectsDuplicate() {
        when(postRepository.findWithRelationsById(POST_ID)).thenReturn(Optional.of(post));
        when(postReportRepository.existsByPost_IdAndReporter_Id(POST_ID, RENTER_ID)).thenReturn(true);

        AppException exception = assertThrows(AppException.class,
                () -> reportService.createReport(renterPrincipal, POST_ID, new CreateReportRequest("Spam", null)));

        assertEquals(ErrorCode.REPORT_ALREADY_EXISTS, exception.getErrorCode());
    }

    @Test
    void getReports_invalidStatusFails() {
        AppException exception = assertThrows(AppException.class,
                () -> reportService.getReports("WRONG", PageRequest.of(0, 20)));

        assertEquals(ErrorCode.REPORT_STATUS_INVALID, exception.getErrorCode());
    }

    @Test
    void getReports_filtersByStatus() {
        when(postReportRepository.findByStatusOrderByCreatedAtDescIdDesc(
                eq("PENDING"), any(Pageable.class)))
                .thenReturn(new PageImpl<>(java.util.List.of(report)));

        var result = reportService.getReports("PENDING", PageRequest.of(0, 20));

        assertEquals(1, result.content().size());
        assertEquals("Spam", result.content().get(0).reason());
    }

    @Test
    void getReport_reporterCanViewOwn() {
        when(postReportRepository.findWithRelationsById(REPORT_ID)).thenReturn(Optional.of(report));

        ReportResponse response = reportService.getReport(renterPrincipal, REPORT_ID);

        assertEquals(REPORT_ID, response.id());
    }

    @Test
    void getReport_forbiddenForOutsider() {
        when(postReportRepository.findWithRelationsById(REPORT_ID)).thenReturn(Optional.of(report));

        AuthPrincipal outsider = new AuthPrincipal(
                103L, 99L, "other", "x@t.vn", "Người lạ", "RENTER");

        AppException exception = assertThrows(AppException.class,
                () -> reportService.getReport(outsider, REPORT_ID));

        assertEquals(ErrorCode.REPORT_FORBIDDEN, exception.getErrorCode());
    }

    @Test
    void startReview_requiresPendingStatus() {
        when(report.getStatus()).thenReturn("ACCEPTED");
        when(postReportRepository.findWithRelationsById(REPORT_ID)).thenReturn(Optional.of(report));

        AppException exception = assertThrows(AppException.class,
                () -> reportService.startReview(REPORT_ID));

        assertEquals(ErrorCode.REPORT_STATUS_UPDATE_CONFLICT, exception.getErrorCode());
    }

    @Test
    void startReview_movesPendingToReviewing() {
        when(postReportRepository.findWithRelationsById(REPORT_ID)).thenReturn(Optional.of(report));
        when(postReportRepository.save(any(PostReport.class))).thenAnswer(invocation -> invocation.getArgument(0));

        reportService.startReview(REPORT_ID);

        verify(report).setStatus("REVIEWING");
        verify(postReportRepository).save(report);
    }

    @Test
    void resolveReport_marksAcceptedWithReviewer() {
        when(postReportRepository.findWithRelationsById(REPORT_ID)).thenReturn(Optional.of(report));
        when(userRepository.findById(ADMIN_ID)).thenReturn(Optional.of(mock(User.class)));
        when(postReportRepository.save(any(PostReport.class))).thenAnswer(invocation -> invocation.getArgument(0));

        reportService.resolveReport(ADMIN_ID, REPORT_ID, true, new ReviewReportRequest("Vi phạm thật"));

        verify(report).setStatus("ACCEPTED");
        verify(report).setReviewedAt(any(java.time.LocalDateTime.class));
        // Người gửi báo cáo nhận thông báo + email; chủ trọ nhận cảnh báo tin bị ẩn.
        verify(notificationService).notify(
                eq(RENTER_ID), eq("REPORT_ACCEPTED"), any(), eq("POST"), eq(POST_ID));
        verify(notificationService).notify(
                eq(OWNER_ID), eq("POST_HIDDEN"), any(), eq("POST"), eq(POST_ID));
        verify(notificationEmailService).sendNotificationEmail(eq("renter@test.vn"), any(), any());
        verify(notificationEmailService).sendNotificationEmail(eq("owner@test.vn"), any(), any());
    }

    @Test
    void resolveReport_rejectedNotifiesReporterOnly() {
        when(postReportRepository.findWithRelationsById(REPORT_ID)).thenReturn(Optional.of(report));
        when(userRepository.findById(ADMIN_ID)).thenReturn(Optional.of(mock(User.class)));
        when(postReportRepository.save(any(PostReport.class))).thenAnswer(invocation -> invocation.getArgument(0));

        reportService.resolveReport(ADMIN_ID, REPORT_ID, false, new ReviewReportRequest(null));

        verify(notificationService).notify(
                eq(RENTER_ID), eq("REPORT_REJECTED"), any(), eq("POST"), eq(POST_ID));
        verify(notificationService, never()).notify(
                eq(OWNER_ID), eq("POST_HIDDEN"), any(), any(), any());
    }

    @Test
    void resolveReport_rejectsAlreadyResolved() {
        when(report.getStatus()).thenReturn("ACCEPTED");
        when(postReportRepository.findWithRelationsById(REPORT_ID)).thenReturn(Optional.of(report));

        AppException exception = assertThrows(AppException.class,
                () -> reportService.resolveReport(ADMIN_ID, REPORT_ID, false, new ReviewReportRequest(null)));

        assertEquals(ErrorCode.REPORT_STATUS_UPDATE_CONFLICT, exception.getErrorCode());
    }
}
