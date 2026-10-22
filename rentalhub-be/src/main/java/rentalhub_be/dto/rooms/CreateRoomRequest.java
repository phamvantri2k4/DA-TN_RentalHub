package rentalhub_be.dto.rooms;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record CreateRoomRequest(

        @NotNull(message = "Vui lòng chọn nhà trọ")
        Long hostelId,

        @NotBlank(message = "Vui lòng nhập tên phòng")
        @Size(max = 200, message = "Tên phòng tối đa 200 ký tự")
        String name,

        @Size(max = 2000, message = "Mô tả tối đa 2000 ký tự")
        String description,

        @NotNull(message = "Vui lòng nhập giá thuê")
        @DecimalMin(value = "0", message = "Giá thuê phải lớn hơn hoặc bằng 0")
        @Digits(integer = 16, fraction = 2, message = "Giá thuê tối đa 2 chữ số thập phân")
        BigDecimal price,

        @DecimalMin(value = "0", message = "Tiền cọc phải lớn hơn hoặc bằng 0")
        @Digits(integer = 16, fraction = 2, message = "Tiền cọc tối đa 2 chữ số thập phân")
        BigDecimal deposit,

        @DecimalMin(value = "0", inclusive = false, message = "Diện tích phải lớn hơn 0")
        @Digits(integer = 6, fraction = 2, message = "Diện tích tối đa 2 chữ số thập phân")
        BigDecimal area) {

    public CreateRoomRequest {
        name = name == null ? null : name.trim();
        description = trimToNull(description);
        deposit = deposit == null ? BigDecimal.ZERO : deposit;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
