package rentalhub_be.common.constant;

public final class InvoiceEmailType {

    private InvoiceEmailType() {
    }

    /** Email hóa đơn gửi cho người thuê khi hóa đơn được phát hành. */
    public static final String INVOICE_ISSUED = "INVOICE_ISSUED";

    /** Email nhắc chủ trọ ghi điện nước trước hạn thanh toán 3 ngày. */
    public static final String OWNER_UTILITY_REMINDER = "OWNER_UTILITY_REMINDER";

    /** Email nhắc người thuê thanh toán hóa đơn đã quá hạn. */
    public static final String RENTER_OVERDUE_REMINDER = "RENTER_OVERDUE_REMINDER";

    /**
     * Tiền tố email cảnh báo chủ trọ về hóa đơn quá hạn. Mỗi cấp độ cảnh báo
     * (0/3/7/15 ngày) dùng một loại riêng {@code OWNER_OVERDUE_ALERT_<level>} để
     * khóa unique (hợp đồng, kỳ, loại) chống gửi trùng theo từng cấp độ.
     */
    public static final String OWNER_OVERDUE_ALERT_PREFIX = "OWNER_OVERDUE_ALERT_";

    /** Loại email cảnh báo chủ trọ cho cấp độ quá hạn {@code levelDays} ngày. */
    public static String ownerOverdueAlertType(int levelDays) {
        return OWNER_OVERDUE_ALERT_PREFIX + levelDays;
    }
}
