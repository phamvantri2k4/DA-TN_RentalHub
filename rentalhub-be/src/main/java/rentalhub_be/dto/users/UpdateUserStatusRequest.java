package rentalhub_be.dto.users;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.util.Locale;

public record UpdateUserStatusRequest(

        @NotBlank(message = "Trạng thái không được để trống")
        @Pattern(regexp = "^(ACTIVE|INACTIVE)$", message = "Trạng thái chỉ nhận giá trị ACTIVE hoặc INACTIVE")
        String status) {

    public UpdateUserStatusRequest {
        status = status == null ? null : status.trim().toUpperCase(Locale.ROOT);
    }
}
