package rentalhub_be.dto.invoices;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Một dòng lịch sử thanh toán của hóa đơn (bảng UtilityBillPayments). */
public record InvoicePaymentRecordResponse(
        Long id,
        Long invoiceId,
        Long paidByUserId,
        String paidByName,
        BigDecimal amount,
        String paymentMethod,
        String status,
        String transactionReference,
        LocalDateTime paidAt,
        LocalDateTime createdAt,
        String note) {
}
