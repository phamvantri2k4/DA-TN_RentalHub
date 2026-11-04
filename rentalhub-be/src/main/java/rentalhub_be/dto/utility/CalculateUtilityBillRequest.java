package rentalhub_be.dto.utility;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/**
 * Yêu cầu tính điện nước cho một phòng trong một kỳ (tháng/năm). Trong lần
 * tính đầu tiên của phòng, chủ trọ phải nhập cả chỉ số đầu kỳ và cuối kỳ;
 * từ kỳ sau chỉ số đầu kỳ tự lấy từ kỳ trước (previousElectricityIndex tuỳ chọn).
 */
public record CalculateUtilityBillRequest(

        @NotNull(message = "Vui lòng chọn tháng của kỳ thanh toán")
        @Min(value = 1, message = "Tháng phải từ 1 đến 12")
        @Max(value = 12, message = "Tháng phải từ 1 đến 12")
        Integer periodMonth,

        @NotNull(message = "Vui lòng chọn năm của kỳ thanh toán")
        @Min(value = 2000, message = "Năm không hợp lệ")
        @Max(value = 2999, message = "Năm không hợp lệ")
        Integer periodYear,

        /** Chỉ số điện đầu kỳ; bắt buộc khi phòng chưa có kỳ nào được lưu. */
        @DecimalMin(value = "0", message = "Chỉ số điện đầu kỳ phải lớn hơn hoặc bằng 0")
        @Digits(integer = 10, fraction = 2, message = "Chỉ số điện tối đa 2 chữ số thập phân")
        BigDecimal previousElectricityIndex,

        @NotNull(message = "Vui lòng nhập chỉ số điện cuối kỳ")
        @DecimalMin(value = "0", message = "Chỉ số điện cuối kỳ phải lớn hơn hoặc bằng 0")
        @Digits(integer = 10, fraction = 2, message = "Chỉ số điện tối đa 2 chữ số thập phân")
        BigDecimal currentElectricityIndex,

        @NotNull(message = "Vui lòng nhập đơn giá điện")
        @DecimalMin(value = "0", message = "Đơn giá điện phải lớn hơn hoặc bằng 0")
        @Digits(integer = 16, fraction = 2, message = "Đơn giá điện tối đa 2 chữ số thập phân")
        BigDecimal electricityUnitPrice,

        @NotNull(message = "Vui lòng nhập đơn giá nước")
        @DecimalMin(value = "0", message = "Đơn giá nước phải lớn hơn hoặc bằng 0")
        @Digits(integer = 16, fraction = 2, message = "Đơn giá nước tối đa 2 chữ số thập phân")
        BigDecimal waterUnitPrice) {
}
