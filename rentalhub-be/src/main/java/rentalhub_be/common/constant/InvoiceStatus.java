package rentalhub_be.common.constant;

import java.util.List;

public final class InvoiceStatus {

    private InvoiceStatus() {
    }

    public static final String PENDING_UTILITY = "PENDING_UTILITY";
    public static final String UNPAID = "UNPAID";
    public static final String PAID = "PAID";
    public static final String OVERDUE = "OVERDUE";
    public static final String CANCELLED = "CANCELLED";

    /** Toàn bộ trạng thái hợp lệ, dùng khi lọc danh sách hóa đơn. */
    public static final List<String> ALL =
            List.of(PENDING_UTILITY, UNPAID, PAID, OVERDUE, CANCELLED);
}
