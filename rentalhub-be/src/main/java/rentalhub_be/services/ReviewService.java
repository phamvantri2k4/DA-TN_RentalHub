package rentalhub_be.services;

import java.util.List;
import org.springframework.data.domain.Pageable;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.config.AuthPrincipal;
import rentalhub_be.dto.reviews.ContractReviewEligibilityResponse;
import rentalhub_be.dto.reviews.CreateReviewRequest;
import rentalhub_be.dto.reviews.OwnerReviewSummaryResponse;
import rentalhub_be.dto.reviews.ReviewResponse;
import rentalhub_be.dto.reviews.UpdateReviewRequest;

public interface ReviewService {

    /** Người thuê tạo đánh giá cho hợp đồng của chính mình (đã xác minh điều kiện). */
    ReviewResponse create(AuthPrincipal principal, CreateReviewRequest request);

    /** Người thuê chỉnh sửa đánh giá của chính mình (không đổi contract/tenant/owner). */
    ReviewResponse update(AuthPrincipal principal, Long reviewId, UpdateReviewRequest request);

    /** Kiểm tra quyền đánh giá một hợp đồng: 404/403 nếu không hợp lệ. */
    ContractReviewEligibilityResponse getEligibility(AuthPrincipal principal, Long contractId);

    /** Danh sách hợp đồng của người thuê hiện tại đang đủ điều kiện đánh giá. */
    List<ContractReviewEligibilityResponse> listEligible(AuthPrincipal principal);

    /** Đánh giá uy tín của một chủ trọ (phân trang, chỉ review VISIBLE). */
    PageResponse<ReviewResponse> listByOwner(Long ownerId, Pageable pageable);

    /** Thống kê điểm uy tín của một chủ trọ. */
    OwnerReviewSummaryResponse getSummary(Long ownerId);

    /** Đánh giá người thuê hiện tại đã gửi. */
    PageResponse<ReviewResponse> listMine(AuthPrincipal principal, Pageable pageable);

    /** Admin kiểm duyệt: chỉ đổi trạng thái VISIBLE/HIDDEN, không xóa dữ liệu gốc. */
    ReviewResponse moderate(Long reviewId, String status);
}
 