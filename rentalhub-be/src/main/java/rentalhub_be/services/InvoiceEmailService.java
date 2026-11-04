package rentalhub_be.services;

import rentalhub_be.entities.Invoice;

public interface InvoiceEmailService {

    /**
     * Gửi email hóa đơn cho người thuê. Idempotency theo
     * (hợp đồng, kỳ, INVOICE_ISSUED): đã có log thì không gửi lại. Trả về
     * trạng thái cuối của log (SENT/FAILED/PENDING).
     */
    String sendInvoiceIssuedEmail(Invoice invoice, java.time.LocalDateTime now);

    /** Thu hồi log SENDING treo (crash giữa chừng) về FAILED. Trả số log thu hồi. */
    int reapStaleSendingLogs(java.time.LocalDateTime staleBefore);

    /**
     * Retry email FAILED còn lượt (tối đa 5 lần), lần thử cuối cách đây đủ lâu.
     * Trả số email đã retry.
     */
    int retryFailedEmails(java.time.LocalDateTime lastAttemptBefore, java.time.LocalDateTime now);
}
