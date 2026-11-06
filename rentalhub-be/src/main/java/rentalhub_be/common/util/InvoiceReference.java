package rentalhub_be.common.util;

import java.util.OptionalLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Mã tham chiếu chuyển khoản của hóa đơn: INV{id}. Dùng chung cho email,
 * màn hình hóa đơn và đối soát SePay để không lệch định dạng.
 */
public final class InvoiceReference {

    public static final String PREFIX = "INV";

    private static final Pattern PATTERN =
            Pattern.compile("\\b" + PREFIX + "(\\d+)\\b", Pattern.CASE_INSENSITIVE);

    private InvoiceReference() {
    }

    /** Mã tham chiếu hiển thị trên hóa đơn/email/QR. */
    public static String paymentReference(Long invoiceId) {
        return PREFIX + invoiceId;
    }

    /** Tìm id hóa đơn trong nội dung chuyển khoản; empty khi không có mã hợp lệ. */
    public static OptionalLong extractInvoiceId(String content) {
        if (content == null) {
            return OptionalLong.empty();
        }
        Matcher matcher = PATTERN.matcher(content);
        if (!matcher.find()) {
            return OptionalLong.empty();
        }
        try {
            return OptionalLong.of(Long.parseLong(matcher.group(1)));
        } catch (NumberFormatException exception) {
            return OptionalLong.empty();
        }
    }
}
