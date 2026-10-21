package rentalhub_be.dto.hostels;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.util.Locale;

public record UpdateHostelStatusRequest(

        @NotBlank(message = "Trạng thái không được để trống")
        @Pattern(regexp = "^(ACTIVE|INACTIVE)$",
                message = "Trạng thái chỉ nhận giá trị ACTIVE hoặc INACTIVE")
        String status) {

    public UpdateHostelStatusRequest {
        status = status == null ? null : status.trim().toUpperCase(Locale.ROOT);
    }
}
