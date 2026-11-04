package rentalhub_be.dto.invoices;

import java.time.LocalDateTime;

/** Trạng thái email hóa đơn của kỳ: trạng thái log, thời điểm gửi, số lần thử. */
public record InvoiceEmailInfo(
        String status,
        LocalDateTime sentAt,
        int attemptCount) {
}
