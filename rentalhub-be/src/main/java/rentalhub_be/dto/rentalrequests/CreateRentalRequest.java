package rentalhub_be.dto.rentalrequests;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Locale;
import rentalhub_be.common.constant.RentalRequestType;

public record CreateRentalRequest(

        @NotNull(message = "Vui lòng chọn phòng")
        Long roomId,

        @NotBlank(message = "Loại yêu cầu không được để trống")
        @Pattern(regexp = "^(RENT|VIEWING|MOVE_OUT)$",
                message = "Loại yêu cầu chỉ nhận giá trị RENT, VIEWING hoặc MOVE_OUT")
        String requestType,

        @Size(max = 1000, message = "Ghi chú tối đa 1000 ký tự")
        String note) {

    public CreateRentalRequest {
        requestType = requestType == null || requestType.isBlank()
                ? RentalRequestType.RENT
                : requestType.trim().toUpperCase(Locale.ROOT);
        note = trimToNull(note);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
