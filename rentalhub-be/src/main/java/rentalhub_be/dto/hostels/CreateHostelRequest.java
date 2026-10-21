package rentalhub_be.dto.hostels;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record CreateHostelRequest(

        @NotBlank(message = "Vui lòng nhập tên nhà trọ")
        @Size(max = 150, message = "Tên nhà trọ tối đa 150 ký tự")
        String name,

        @NotBlank(message = "Vui lòng nhập địa chỉ")
        @Size(max = 500, message = "Địa chỉ tối đa 500 ký tự")
        String address,

        @Size(max = 100, message = "Phường/xã tối đa 100 ký tự")
        String ward,

        @NotBlank(message = "Vui lòng nhập tỉnh/thành phố")
        @Size(max = 100, message = "Tỉnh/thành phố tối đa 100 ký tự")
        String province,

        @DecimalMin(value = "-90", message = "Vĩ độ phải từ -90 đến 90")
        @DecimalMax(value = "90", message = "Vĩ độ phải từ -90 đến 90")
        @Digits(integer = 3, fraction = 7, message = "Vĩ độ tối đa 7 chữ số thập phân")
        BigDecimal latitude,

        @DecimalMin(value = "-180", message = "Kinh độ phải từ -180 đến 180")
        @DecimalMax(value = "180", message = "Kinh độ phải từ -180 đến 180")
        @Digits(integer = 3, fraction = 7, message = "Kinh độ tối đa 7 chữ số thập phân")
        BigDecimal longitude,

        @Size(max = 2000, message = "Mô tả tối đa 2000 ký tự")
        String description) {

    public CreateHostelRequest {
        name = trim(name);
        address = trim(address);
        ward = blankToNull(ward);
        province = trim(province);
        description = blankToNull(description);
    }

    @JsonIgnore
    @AssertTrue(message = "Vĩ độ và kinh độ phải được nhập cùng nhau")
    public boolean isCoordinatePairValid() {
        return (latitude == null) == (longitude == null);
    }

    private static String trim(String value) {
        return value == null ? null : value.trim();
    }

    private static String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
