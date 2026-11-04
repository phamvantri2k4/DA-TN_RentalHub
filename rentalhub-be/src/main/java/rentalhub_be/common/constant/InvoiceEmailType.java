package rentalhub_be.common.constant;

public final class InvoiceEmailType {

    private InvoiceEmailType() {
    }

    /** Email hóa đơn gửi cho người thuê khi hóa đơn được phát hành. */
    public static final String INVOICE_ISSUED = "INVOICE_ISSUED";

    /** Email nhắc chủ trọ ghi điện nước trước hạn thanh toán 3 ngày. */
    public static final String OWNER_UTILITY_REMINDER = "OWNER_UTILITY_REMINDER";
}
