package rentalhub_be.common.constant;

import java.util.List;

/**
 * Phương thức thanh toán của bản ghi ghi nhận tiền (bảng UtilityBillPayments).
 * Phải khớp ràng buộc CK_UtilityBillPayments_PaymentMethod trong schema V1.
 */
public final class PaymentMethod {

    private PaymentMethod() {
    }

    public static final String CASH = "CASH";
    public static final String BANK_TRANSFER = "BANK_TRANSFER";
    public static final String VNPAY = "VNPAY";
    public static final String OTHER = "OTHER";

    /** Toàn bộ giá trị hợp lệ, dùng khi validate request. */
    public static final List<String> ALL =
            List.of(CASH, BANK_TRANSFER, VNPAY, OTHER);
}
