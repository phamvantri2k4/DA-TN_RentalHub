package rentalhub_be.dto.invoices;

import java.math.BigDecimal;
import java.util.List;

/**
 * Một hóa đơn trong lịch sử thanh toán của phòng: kỳ, trạng thái, tổng tiền,
 * đã nhận, còn nợ và các lần ghi nhận thanh toán (mới nhất trước).
 */
public record RoomInvoicePaymentHistoryResponse(
        Long invoiceId,
        Integer periodMonth,
        Integer periodYear,
        String status,
        BigDecimal totalAmount,
        BigDecimal paidAmount,
        BigDecimal remainingAmount,
        List<InvoicePaymentRecordResponse> payments) {
}
