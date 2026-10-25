package rentalhub_be.dto.posts;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.util.Locale;

public record UpdatePostStatusRequest(

        @NotBlank(message = "Trạng thái không được để trống")
        @Pattern(regexp = "^(PUBLISHED|HIDDEN)$",
                message = "Trạng thái chỉ nhận giá trị PUBLISHED hoặc HIDDEN")
        String status) {

    public UpdatePostStatusRequest {
        status = status == null ? null : status.trim().toUpperCase(Locale.ROOT);
    }
}
