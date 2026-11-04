package rentalhub_be.dto.invoices;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Yêu cầu tạo hóa đơn thủ công cho một phòng/kỳ từ màn hình chi tiết phòng. */
public record CreateInvoiceRequest(

        @NotNull(message = "Vui lòng chọn tháng của kỳ thanh toán")
        @Min(value = 1, message = "Tháng phải từ 1 đến 12")
        @Max(value = 12, message = "Tháng phải từ 1 đến 12")
        Integer periodMonth,

        @NotNull(message = "Vui lòng chọn năm của kỳ thanh toán")
        @Min(value = 2000, message = "Năm không hợp lệ")
        @Max(value = 2999, message = "Năm không hợp lệ")
        Integer periodYear,

        @Size(max = 500, message = "Ghi chú tối đa 500 ký tự")
        String note) {
}
