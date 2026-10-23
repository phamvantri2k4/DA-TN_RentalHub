package rentalhub_be.dto.rooms;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.util.Locale;

public record UpdateRoomStatusRequest(

        @NotBlank(message = "Trạng thái không được để trống")
        @Pattern(regexp = "^(AVAILABLE|RENTED|UNAVAILABLE)$",
                message = "Trạng thái chỉ nhận giá trị AVAILABLE, RENTED hoặc UNAVAILABLE")
        String status) {

    public UpdateRoomStatusRequest {
        status = status == null ? null : status.trim().toUpperCase(Locale.ROOT);
    }
}
