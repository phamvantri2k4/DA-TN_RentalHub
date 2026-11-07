package rentalhub_be.dto.reviews;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Kết quả kiểm tra quyền đánh giá một hợp đồng thuê. `reasons` chứa các lý do
 * không đủ điều kiện (tiếng Việt) để hiển thị trực tiếp cho người thuê.
 */
public record ContractReviewEligibilityResponse(
        Long contractId,
        boolean eligible,
        String roomName,
        String hostelName,
        Long ownerId,
        String ownerName,
        LocalDateTime startDate,
        LocalDateTime endDate,
        LocalDateTime endedAt,
        long monthsRented,
        int minMonthsRequired,
        boolean alreadyReviewed,
        Long existingReviewId,
        List<String> reasons) {
}
