package rentalhub_be.dto.invoices;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Hóa đơn trong danh sách/kết quả tạo. `emailStatus`/`attemptCount` chỉ điền
 * khi có log email của kỳ (danh sách thường để null); `utilityPending` là
 * trạng thái chờ điện nước để UI tô màu.
 */
public record InvoiceResponse(
        Long id,
        Long contractId,
        Long roomId,
        String roomName,
        Long hostelId,
        String hostelName,
        Long renterId,
        String renterName,
        Integer periodMonth,
        Integer periodYear,
        BigDecimal rentAmount,
        BigDecimal electricityAmount,
        BigDecimal waterAmount,
        BigDecimal totalAmount,
        LocalDateTime issuedAt,
        LocalDate dueDate,
        String status,
        boolean utilityPending,
        String note,
        String paymentReference,
        String emailStatus,
        Integer attemptCount,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
