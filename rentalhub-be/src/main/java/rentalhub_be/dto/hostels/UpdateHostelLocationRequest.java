package rentalhub_be.dto.hostels;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record UpdateHostelLocationRequest(
        @DecimalMin(value = "-90", message = "Vĩ độ phải từ -90 đến 90")
        @DecimalMax(value = "90", message = "Vĩ độ phải từ -90 đến 90")
        @Digits(integer = 3, fraction = 7, message = "Vĩ độ tối đa 7 chữ số thập phân")
        BigDecimal latitude,

        @DecimalMin(value = "-180", message = "Kinh độ phải từ -180 đến 180")
        @DecimalMax(value = "180", message = "Kinh độ phải từ -180 đến 180")
        @Digits(integer = 3, fraction = 7, message = "Kinh độ tối đa 7 chữ số thập phân")
        BigDecimal longitude,

        @Size(max = 500, message = "Địa chỉ tối đa 500 ký tự")
        String address,

        @Size(max = 100, message = "Phường/xã tối đa 100 ký tự")
        String ward,

        @Size(max = 100, message = "Tỉnh/thành phố tối đa 100 ký tự")
        String province) {

    @JsonIgnore
    @AssertTrue(message = "Vĩ độ và kinh độ phải được nhập cùng nhau")
    public boolean isCoordinatePairValid() {
        return (latitude == null) == (longitude == null);
    }
}
