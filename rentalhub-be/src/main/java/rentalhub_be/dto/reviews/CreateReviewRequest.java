package rentalhub_be.dto.reviews;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Yêu cầu tạo đánh giá uy tín chủ trọ. Chỉ cần rentalContractId + rating + comment:
 * TenantId và OwnerId đều do backend tự suy ra từ hợp đồng, client không được phép gửi.
 */
public record CreateReviewRequest(

        @NotNull(message = "Vui lòng chọn hợp đồng cần đánh giá")
        Long rentalContractId,

        @NotNull(message = "Vui lòng chọn số sao đánh giá")
        @Min(value = 1, message = "Số sao đánh giá tối thiểu là 1")
        @Max(value = 5, message = "Số sao đánh giá tối đa là 5")
        Integer rating,

        @NotBlank(message = "Vui lòng nhập nội dung đánh giá")
        @Size(max = 2000, message = "Nội dung đánh giá tối đa 2000 ký tự")
        String comment,

        @Min(value = 1, message = "Số sao chủ trọ tối thiểu là 1")
        @Max(value = 5, message = "Số sao chủ trọ tối đa là 5")
        Integer ownerRating) {
}
