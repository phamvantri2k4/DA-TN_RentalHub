package rentalhub_be.dto.invoices;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Tổng nợ của một hợp đồng/phòng đang có hóa đơn quá hạn (OVERDUE). Dùng cho
 * màn công nợ của chủ trọ: biết phòng nào còn nợ, nợ bao nhiêu và nợ lâu nhất
 * bao nhiêu ngày.
 */
public record InvoiceDebtSummaryResponse(
        Long contractId,
        Long roomId,
        String roomName,
        Long hostelId,
        String hostelName,
        Long renterId,
        String renterName,
        Long overdueCount,
        BigDecimal totalDue,
        LocalDate oldestDueDate,
        long daysOverdue) {
}
