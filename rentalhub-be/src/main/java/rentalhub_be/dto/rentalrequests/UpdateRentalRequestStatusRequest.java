package rentalhub_be.dto.rentalrequests;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.util.Locale;

public record UpdateRentalRequestStatusRequest(

        @NotBlank(message = "Trạng thái không được để trống")
        @Pattern(regexp = "^(ACCEPTED|REJECTED)$",
                message = "Trạng thái chỉ nhận giá trị ACCEPTED hoặc REJECTED")
        String status) {

    public UpdateRentalRequestStatusRequest {
        status = status == null ? null : status.trim().toUpperCase(Locale.ROOT);
    }
}
