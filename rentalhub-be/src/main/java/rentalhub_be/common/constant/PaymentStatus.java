package rentalhub_be.common.constant;

import java.util.List;

/**
 * Trạng thái của một bản ghi thanh toán (bảng UtilityBillPayments). Phải khớp
 * ràng buộc CK_UtilityBillPayments_Status trong schema V1. Ghi nhận tiền của
 * chủ trọ luôn tạo bản ghi SUCCESS ngay trong transaction.
 */
public final class PaymentStatus {

    private PaymentStatus() {
    }

    public static final String PENDING = "PENDING";
    public static final String SUCCESS = "SUCCESS";
    public static final String FAILED = "FAILED";
    public static final String REFUNDED = "REFUNDED";

    /** Toàn bộ giá trị hợp lệ. */
    public static final List<String> ALL =
            List.of(PENDING, SUCCESS, FAILED, REFUNDED);
}
