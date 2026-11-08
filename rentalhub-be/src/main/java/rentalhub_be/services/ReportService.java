package rentalhub_be.services;

import org.springframework.data.domain.Pageable;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.config.AuthPrincipal;
import rentalhub_be.dto.reports.CreateReportRequest;
import rentalhub_be.dto.reports.ReportResponse;
import rentalhub_be.dto.reports.ReviewReportRequest;

/** Báo cáo vi phạm tin đăng: người thuê tạo, admin xem/duyệt/kiểm duyệt tin. */
public interface ReportService {

    /** Người thuê báo cáo một tin đăng (mỗi người một báo cáo cho mỗi tin). */
    ReportResponse createReport(AuthPrincipal principal, Long postId, CreateReportRequest request);

    /** Danh sách báo cáo cho admin, lọc trạng thái tùy chọn. */
    PageResponse<ReportResponse> getReports(String status, Pageable pageable);

    /** Báo cáo do người gọi đã gửi. */
    PageResponse<ReportResponse> getMyReports(AuthPrincipal principal, Pageable pageable);

    /** Chi tiết một báo cáo — admin hoặc người gửi. */
    ReportResponse getReport(AuthPrincipal principal, Long reportId);

    /** Admin chuyển báo cáo sang REVIEWING (nhận xử lý). */
    ReportResponse startReview(Long reportId);

    /** Admin chốt báo cáo: ACCEPTED (tin vi phạm) hoặc REJECTED (không vi phạm). */
    ReportResponse resolveReport(Long adminUserId, Long reportId, boolean accepted, ReviewReportRequest request);

    /** Admin ẩn/hiện tin đăng bị báo cáo — đồng bộ trạng thái với chủ trọ. */
    rentalhub_be.dto.posts.PostResponse moderateListing(Long postId, String status);
}
