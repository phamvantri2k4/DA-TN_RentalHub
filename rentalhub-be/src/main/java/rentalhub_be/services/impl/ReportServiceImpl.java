package rentalhub_be.services.impl;

import java.time.LocalDateTime;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rentalhub_be.common.constant.PostStatus;
import rentalhub_be.common.constant.ReportStatus;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.common.util.PageRequestUtils;
import rentalhub_be.config.AuthPrincipal;
import rentalhub_be.dto.reports.CreateReportRequest;
import rentalhub_be.dto.reports.ReportResponse;
import rentalhub_be.dto.reports.ReviewReportRequest;
import rentalhub_be.entities.Post;
import rentalhub_be.entities.PostReport;
import rentalhub_be.entities.User;
import rentalhub_be.mapper.PostMapper;
import rentalhub_be.mapper.ReportMapper;
import rentalhub_be.repository.PostReportRepository;
import rentalhub_be.repository.PostRepository;
import rentalhub_be.repository.UserRepository;
import rentalhub_be.services.NotificationEmailService;
import rentalhub_be.services.NotificationService;
import rentalhub_be.services.ReportService;

@Service
public class ReportServiceImpl implements ReportService {

    private static final int DEFAULT_PAGE_SIZE = 20;

    private final PostReportRepository postReportRepository;
    private final PostRepository postRepository;
    private final UserRepository userRepository;
    private final ReportMapper reportMapper;
    private final PostMapper postMapper;
    private final NotificationService notificationService;
    private final NotificationEmailService notificationEmailService;

    public ReportServiceImpl(PostReportRepository postReportRepository,
            PostRepository postRepository, UserRepository userRepository,
            ReportMapper reportMapper, PostMapper postMapper,
            NotificationService notificationService,
            NotificationEmailService notificationEmailService) {
        this.postReportRepository = postReportRepository;
        this.postRepository = postRepository;
        this.userRepository = userRepository;
        this.reportMapper = reportMapper;
        this.postMapper = postMapper;
        this.notificationService = notificationService;
        this.notificationEmailService = notificationEmailService;
    }

    @Override
    @Transactional
    public ReportResponse createReport(AuthPrincipal principal, Long postId, CreateReportRequest request) {
        Post post = postRepository.findWithRelationsById(postId)
                .orElseThrow(() -> new AppException(ErrorCode.POST_NOT_FOUND,
                        "Không tìm thấy tin đăng.", HttpStatus.NOT_FOUND));

        // Không tự báo tin đăng của chính mình.
        User owner = post.getRoom().getHostel().getOwner();
        if (owner != null && owner.getId().equals(principal.userId())) {
            throw new AppException(ErrorCode.REPORT_FORBIDDEN,
                    "Bạn không thể tự báo cáo tin đăng của chính mình.", HttpStatus.FORBIDDEN);
        }

        if (postReportRepository.existsByPost_IdAndReporter_Id(postId, principal.userId())) {
            throw new AppException(ErrorCode.REPORT_ALREADY_EXISTS,
                    "Bạn đã báo cáo tin đăng này rồi. Vui lòng chờ quản trị viên xử lý.", HttpStatus.CONFLICT);
        }

        PostReport report = new PostReport();
        report.setPost(post);
        report.setReporter(referencedUser(principal.userId()));
        report.setReason(request.reason().trim());
        report.setDescription(request.description() != null ? request.description().trim() : null);
        report.setStatus(ReportStatus.PENDING);

        PostReport saved = postReportRepository.saveAndFlush(report);
        return reportMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ReportResponse> getReports(String status, Pageable pageable) {
        Pageable pageRequest = PageRequestUtils.sanitize(
                pageable, DEFAULT_PAGE_SIZE, PageRequestUtils.desc("createdAt"));

        Page<PostReport> reports;
        if (status == null || status.isBlank()) {
            reports = postReportRepository.findAllByOrderByCreatedAtDescIdDesc(pageRequest);
        } else {
            if (!ReportStatus.ALL.contains(status)) {
                throw new AppException(ErrorCode.REPORT_STATUS_INVALID,
                        "Trạng thái báo cáo không hợp lệ.", HttpStatus.BAD_REQUEST);
            }
            reports = postReportRepository.findByStatusOrderByCreatedAtDescIdDesc(status, pageRequest);
        }

        return PageResponse.of(reports.map(reportMapper::toResponse));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ReportResponse> getMyReports(AuthPrincipal principal, Pageable pageable) {
        Pageable pageRequest = PageRequestUtils.sanitize(
                pageable, DEFAULT_PAGE_SIZE, PageRequestUtils.desc("createdAt"));
        Page<PostReport> reports =
                postReportRepository.findByReporter_IdOrderByCreatedAtDescIdDesc(
                        principal.userId(), pageRequest);
        return PageResponse.of(reports.map(reportMapper::toResponse));
    }

    @Override
    @Transactional(readOnly = true)
    public ReportResponse getReport(AuthPrincipal principal, Long reportId) {
        PostReport report = requireReport(reportId);
        boolean isAdmin = "ADMIN".equals(principal.role());
        boolean isReporter = report.getReporter().getId().equals(principal.userId());
        if (!isAdmin && !isReporter) {
            throw new AppException(ErrorCode.REPORT_FORBIDDEN,
                    "Bạn không có quyền xem báo cáo này.", HttpStatus.FORBIDDEN);
        }
        return reportMapper.toResponse(report);
    }

    @Override
    @Transactional
    public ReportResponse startReview(Long reportId) {
        PostReport report = requireReport(reportId);

        if (!ReportStatus.PENDING.equals(report.getStatus())) {
            throw new AppException(ErrorCode.REPORT_STATUS_UPDATE_CONFLICT,
                    "Chỉ báo cáo ở trạng thái PENDING mới có thể nhận xử lý.", HttpStatus.CONFLICT);
        }

        report.setStatus(ReportStatus.REVIEWING);
        return reportMapper.toResponse(postReportRepository.save(report));
    }

    @Override
    @Transactional
    public ReportResponse resolveReport(Long adminUserId, Long reportId, boolean accepted, ReviewReportRequest request) {
        PostReport report = requireReport(reportId);

        if (!ReportStatus.PENDING.equals(report.getStatus())
                && !ReportStatus.REVIEWING.equals(report.getStatus())) {
            throw new AppException(ErrorCode.REPORT_STATUS_UPDATE_CONFLICT,
                    "Báo cáo này đã được xử lý.", HttpStatus.CONFLICT);
        }

        report.setStatus(accepted ? ReportStatus.ACCEPTED : ReportStatus.REJECTED);
        report.setReviewedBy(referencedUser(adminUserId));
        report.setReviewNote(request.reviewNote() != null ? request.reviewNote().trim() : null);
        report.setReviewedAt(LocalDateTime.now());

        PostReport saved = postReportRepository.save(report);
        notifyReportResolved(saved, accepted);
        return reportMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public rentalhub_be.dto.posts.PostResponse moderateListing(Long postId, String status) {
        Post post = postRepository.findWithRelationsById(postId)
                .orElseThrow(() -> new AppException(ErrorCode.POST_NOT_FOUND,
                        "Không tìm thấy tin đăng.", HttpStatus.NOT_FOUND));

        if (!PostStatus.PUBLISHED.equals(status) && !PostStatus.HIDDEN.equals(status)) {
            throw new AppException(ErrorCode.REPORT_STATUS_INVALID,
                    "Trạng thái chỉ nhận giá trị PUBLISHED hoặc HIDDEN", HttpStatus.BAD_REQUEST);
        }

        // Admin chỉ ẩn tin đang hiển thị hoặc hiển thị lại tin đang ẩn — đồng bộ với luồng chủ trọ.
        if (PostStatus.PUBLISHED.equals(status) && !PostStatus.HIDDEN.equals(post.getStatus())) {
            throw new AppException(ErrorCode.REPORT_STATUS_UPDATE_CONFLICT,
                    "Chỉ có thể hiển thị lại tin đăng đang ẩn.", HttpStatus.CONFLICT);
        }
        if (PostStatus.HIDDEN.equals(status) && !PostStatus.PUBLISHED.equals(post.getStatus())) {
            throw new AppException(ErrorCode.REPORT_STATUS_UPDATE_CONFLICT,
                    "Chỉ có thể ẩn tin đăng đang hiển thị.", HttpStatus.CONFLICT);
        }

        post.setStatus(status);
        post.setUpdatedAt(LocalDateTime.now());
        return postMapper.toResponse(postRepository.saveAndFlush(post));
    }

    private PostReport requireReport(Long reportId) {
        return postReportRepository.findWithRelationsById(reportId)
                .orElseThrow(() -> new AppException(ErrorCode.REPORT_NOT_FOUND,
                        "Không tìm thấy báo cáo.", HttpStatus.NOT_FOUND));
    }

    /**
     * Thông báo kết quả xử lý cho người gửi báo cáo; khi chấp nhận (tin vi phạm)
     * còn thông báo cho chủ trọ kèm email — thông báo hiện badge không cần reload.
     */
    private void notifyReportResolved(PostReport report, boolean accepted) {
        String title = report.getPost().getTitle();
        String resolution = accepted ? "đã được chấp nhận" : "đã bị loại bỏ";

        notificationService.notify(
                report.getReporter().getId(),
                accepted ? "REPORT_ACCEPTED" : "REPORT_REJECTED",
                "Báo cáo tin đăng \"" + title + "\" " + resolution + ".",
                "POST",
                report.getPost().getId());
        sendReportEmail(report.getReporter().getEmail(),
                "Báo cáo tin đăng đã được xử lý",
                "Báo cáo của bạn cho tin đăng \"" + title + "\" " + resolution + ".");

        if (accepted) {
            var owner = report.getPost().getRoom().getHostel().getOwner();
            if (owner != null) {
                notificationService.notify(
                        owner.getId(),
                        "POST_HIDDEN",
                        "Tin đăng \"" + title + "\" đã bị ẩn do vi phạm sau khi xử lý báo cáo.",
                        "POST",
                        report.getPost().getId());
                sendReportEmail(owner.getEmail(),
                        "Tin đăng đã bị ẩn",
                        "Tin đăng \"" + title + "\" của bạn đã bị ẩn do vi phạm chính sách.");
            }
        }
    }

    private void sendReportEmail(String toEmail, String subject, String body) {
        if (toEmail == null || toEmail.isBlank()) return;
        notificationEmailService.sendNotificationEmail(toEmail, subject, body);
    }

    private User referencedUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND,
                        "Không tìm thấy người dùng.", HttpStatus.NOT_FOUND));
    }
}
