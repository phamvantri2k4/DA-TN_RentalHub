package rentalhub_be.controllers;

import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.common.response.SuccessResponse;
import rentalhub_be.config.AuthPrincipal;
import rentalhub_be.dto.reports.CreateReportRequest;
import rentalhub_be.dto.reports.ReportResponse;
import rentalhub_be.services.ReportService;

/**
 * Báo cáo vi phạm tin đăng: người thuê tạo báo cáo, admin xem/duyệt/resolve
 * và kiểm duyệt (ẩn/hiện) tin đăng vi phạm.
 */
@RestController
@RequestMapping("/api/reports")
public class ReportController {

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    /** Người thuê báo cáo một tin đăng. */
    @PostMapping("/posts/{postId}")
    @PreAuthorize("hasRole('RENTER')")
    public ResponseEntity<SuccessResponse<ReportResponse>> createReport(
            Authentication authentication,
            @PathVariable Long postId,
            @Valid @RequestBody CreateReportRequest request) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        ReportResponse result = reportService.createReport(principal, postId, request);
        return ResponseEntity.ok(SuccessResponse.ok("Gửi báo cáo thành công", result));
    }

    /** Danh sách báo cáo cho admin (lọc trạng thái tùy chọn). */
    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SuccessResponse<PageResponse<ReportResponse>>> getReports(
            @RequestParam(required = false) String status,
            @PageableDefault(size = 20) Pageable pageable) {
        PageResponse<ReportResponse> result = reportService.getReports(status, pageable);
        return ResponseEntity.ok(SuccessResponse.ok("Lấy danh sách báo cáo thành công", result));
    }

    /** Báo cáo do người gọi đã gửi. */
    @GetMapping("/mine")
    @PreAuthorize("hasRole('RENTER')")
    public ResponseEntity<SuccessResponse<PageResponse<ReportResponse>>> getMyReports(
            Authentication authentication,
            @PageableDefault(size = 20) Pageable pageable) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        PageResponse<ReportResponse> result = reportService.getMyReports(principal, pageable);
        return ResponseEntity.ok(SuccessResponse.ok("Lấy danh sách báo cáo đã gửi thành công", result));
    }

    /** Chi tiết một báo cáo — admin hoặc người gửi. */
    @GetMapping("/{reportId}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<SuccessResponse<ReportResponse>> getReport(
            Authentication authentication,
            @PathVariable Long reportId) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        ReportResponse result = reportService.getReport(principal, reportId);
        return ResponseEntity.ok(SuccessResponse.ok("Lấy chi tiết báo cáo thành công", result));
    }

    /** Admin nhận xử lý báo cáo: PENDING → REVIEWING. */
    @PostMapping("/{reportId}/review")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SuccessResponse<ReportResponse>> startReview(
            @PathVariable Long reportId) {
        ReportResponse result = reportService.startReview(reportId);
        return ResponseEntity.ok(SuccessResponse.ok("Đã nhận xử lý báo cáo", result));
    }

    /** Admin chốt báo cáo là vi phạm (ACCEPTED). */
    @PostMapping("/{reportId}/accept")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SuccessResponse<ReportResponse>> acceptReport(
            Authentication authentication,
            @PathVariable Long reportId,
            @Valid @RequestBody rentalhub_be.dto.reports.ReviewReportRequest request) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        ReportResponse result = reportService.resolveReport(principal.userId(), reportId, true, request);
        return ResponseEntity.ok(SuccessResponse.ok("Đã chấp nhận báo cáo", result));
    }

    /** Admin chốt báo cáo là không vi phạm (REJECTED). */
    @PostMapping("/{reportId}/reject")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SuccessResponse<ReportResponse>> rejectReport(
            Authentication authentication,
            @PathVariable Long reportId,
            @Valid @RequestBody rentalhub_be.dto.reports.ReviewReportRequest request) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        ReportResponse result = reportService.resolveReport(principal.userId(), reportId, false, request);
        return ResponseEntity.ok(SuccessResponse.ok("Đã loại bỏ báo cáo", result));
    }

    /** Admin ẩn/hiện tin đăng bị báo cáo (Listing Moderation). */
    @PostMapping("/posts/{postId}/moderate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SuccessResponse<rentalhub_be.dto.posts.PostResponse>> moderateListing(
            @PathVariable Long postId,
            @Valid @RequestBody rentalhub_be.dto.reports.ModerateListingRequest request) {
        rentalhub_be.dto.posts.PostResponse result =
                reportService.moderateListing(postId, request.status());
        return ResponseEntity.ok(SuccessResponse.ok(
                "HIDDEN".equals(request.status()) ? "Đã ẩn tin đăng vi phạm" : "Đã hiển thị lại tin đăng",
                result));
    }
}
