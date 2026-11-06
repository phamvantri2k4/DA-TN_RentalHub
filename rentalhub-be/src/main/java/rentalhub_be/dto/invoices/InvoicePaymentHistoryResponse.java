package rentalhub_be.dto.invoices;

import java.math.BigDecimal;
import java.util.List;

/** Lịch sử thanh toán của một hóa đơn kèm tổng đã nhận và còn nợ. */
public record InvoicePaymentHistoryResponse(
        Long invoiceId,
        BigDecimal totalAmount,
        BigDecimal paidAmount,
        BigDecimal remainingAmount,
        List<InvoicePaymentRecordResponse> payments) {
}
