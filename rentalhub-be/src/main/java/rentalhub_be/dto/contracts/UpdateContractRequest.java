package rentalhub_be.dto.contracts;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Yêu cầu cập nhật hợp đồng ở trạng thái nháp. Các trường bỏ trống được giữ nguyên;
 * điều khoản bỏ trống sẽ được render lại từ mẫu chuẩn theo dữ liệu mới.
 */
public record UpdateContractRequest(

        LocalDateTime startDate,

        LocalDateTime endDate,

        @DecimalMin(value = "0", message = "Giá thuê phải lớn hơn hoặc bằng 0")
        BigDecimal monthlyPrice,

        @DecimalMin(value = "0", message = "Tiền cọc phải lớn hơn hoặc bằng 0")
        BigDecimal deposit,

        @Min(value = 1, message = "Ngày thanh toán phải từ 1 đến 31")
        @Max(value = 31, message = "Ngày thanh toán phải từ 1 đến 31")
        Integer paymentDueDay,

        @Size(max = 10000, message = "Điều khoản hợp đồng tối đa 10000 ký tự")
        String terms) {
}
