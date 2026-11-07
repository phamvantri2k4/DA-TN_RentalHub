package rentalhub_be.dto.reviews;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/**
 * Yêu cầu chỉnh sửa đánh giá của chính người tạo. Không cho phép thay đổi
 * RentalContractId, TenantId hay OwnerId.
 */
public record UpdateReviewRequest(

        @Min(value = 1, message = "Số sao đánh giá tối thiểu là 1")
        @Max(value = 5, message = "Số sao đánh giá tối đa là 5")
        Integer rating,

        @Size(max = 2000, message = "Nội dung đánh giá tối đa 2000 ký tự")
        String comment,

        @Min(value = 1, message = "Số sao chủ trọ tối thiểu là 1")
        @Max(value = 5, message = "Số sao chủ trọ tối đa là 5")
        Integer ownerRating) {
}
