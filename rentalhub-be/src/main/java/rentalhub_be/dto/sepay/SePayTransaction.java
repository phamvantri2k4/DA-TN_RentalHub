package rentalhub_be.dto.sepay;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Một giao dịch ngân hàng chuẩn hóa từ SePay (webhook hoặc API v2). `sepayId`
 * là ID giao dịch phía SePay (số từ webhook, UUID từ API v2), dùng làm khóa
 * chống trùng (TransactionReference = "SEPAY-{sepayId}").
 */
public record SePayTransaction(
        Long sepayId,
        BigDecimal amountIn,
        String content,
        String referenceNumber,
        LocalDateTime transactionDate,
        String bankName,
        String accountNumber) {

    public SePayTransaction {
        if (sepayId == null) {
            sepayId = UUID.randomUUID().getMostSignificantBits() & Long.MAX_VALUE;
        }
    }
}
