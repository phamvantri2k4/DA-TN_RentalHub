package rentalhub_be.dto.invoices;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Yêu cầu ghi nhận thanh toán của chủ trọ cho một hóa đơn. `transactionDate`
 * là ngày giao dịch theo chủ trọ khai (mặc định hôm nay nếu bỏ trống);
 * `transactionReference` tùy chọn, trùng mã đã tồn tại sẽ bị chặn.
 */
public record RecordPaymentRequest(

        @NotNull(message = "Vui lòng nhập số tiền thanh toán")
        @DecimalMin(value = "0.01", message = "Số tiền thanh toán phải lớn hơn 0")
        BigDecimal amount,

        @NotNull(message = "Vui lòng chọn phương thức thanh toán")
        String paymentMethod,

        LocalDate transactionDate,

        @Size(max = 500, message = "Ghi chú tối đa 500 ký tự")
        String note,

        @Size(max = 191, message = "Mã tham chiếu giao dịch tối đa 191 ký tự")
        String transactionReference) {
}
