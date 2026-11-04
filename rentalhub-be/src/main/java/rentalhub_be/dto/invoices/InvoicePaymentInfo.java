package rentalhub_be.dto.invoices;

import java.math.BigDecimal;

/** Thông tin chuyển khoản từ tài khoản ngân hàng mặc định của chủ trọ. */
public record InvoicePaymentInfo(
        boolean hasBankAccount,
        boolean payable,
        String notPayableReason,
        String bankName,
        String bankAccountNo,
        String bankAccountName,
        String paymentReference,
        String transferInstruction) {
}
