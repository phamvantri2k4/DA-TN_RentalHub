package rentalhub_be.dto.reviews;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Yêu cầu kiểm duyệt review của Admin: chỉ được đổi trạng thái hiển thị. */
public record ReviewModerationRequest(

        @NotBlank(message = "Vui lòng chọn trạng thái review")
        @Pattern(regexp = "(?i)(VISIBLE|HIDDEN)", message = "Trạng thái review chỉ nhận VISIBLE hoặc HIDDEN")
        String status) {
}
