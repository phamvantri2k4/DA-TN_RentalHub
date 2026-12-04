package rentalhub_be.dto.invoices;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Một phòng trong bảng thu tiền theo tháng của chủ trọ. Trạng thái là trạng
 * thái hóa đơn của kỳ, hoặc {@code NOT_CREATED} khi phòng chưa được lập hóa
 * đơn tháng đó.
 */
public record InvoicePeriodRoomResponse(
        Long roomId,
        String roomName,
        Long hostelId,
        String hostelName,
        Long contractId,
        Long renterId,
        String renterName,
        Long invoiceId,
        String status,
        BigDecimal totalAmount,
        BigDecimal paidAmount,
        LocalDate dueDate,
        long overdueDays) {
}
