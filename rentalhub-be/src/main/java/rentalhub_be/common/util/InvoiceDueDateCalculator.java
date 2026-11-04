package rentalhub_be.common.util;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;

/**
 * Tính hạn thanh toán của hóa đơn theo hợp đồng và kỳ (source của kỳ là
 * 1-based). Quy tắc: dùng `paymentDueDay` của hợp đồng; nếu trống thì dùng
 * ngày của `startDate`; ngày vượt số ngày của tháng được chốt về ngày cuối
 * tháng; hạn của kỳ đầu rơi trước ngày bắt đầu thuê thì lấy ngày bắt đầu thuê.
 */
public final class InvoiceDueDateCalculator {

    public static final String SOURCE_PAYMENT_DUE_DAY = "PAYMENT_DUE_DAY";
    public static final String SOURCE_START_DATE = "START_DATE";
    public static final String SOURCE_CONTRACT_START = "CONTRACT_START";

    private InvoiceDueDateCalculator() {
    }

    public record InvoiceDueDate(LocalDate dueDate, String source) {
    }

    public static InvoiceDueDate calculate(
            Integer paymentDueDay, LocalDateTime contractStart, int periodYear, int periodMonth) {
        LocalDate startDate = contractStart.toLocalDate();
        YearMonth period = YearMonth.of(periodYear, periodMonth);
        int lastDay = period.lengthOfMonth();

        if (paymentDueDay != null) {
            LocalDate due = period.atDay(Math.min(paymentDueDay, lastDay));
            if (period.equals(YearMonth.from(startDate)) && due.isBefore(startDate)) {
                return new InvoiceDueDate(startDate, SOURCE_CONTRACT_START);
            }
            return new InvoiceDueDate(due, SOURCE_PAYMENT_DUE_DAY);
        }

        LocalDate due = period.atDay(Math.min(startDate.getDayOfMonth(), lastDay));
        if (period.equals(YearMonth.from(startDate)) && due.isBefore(startDate)) {
            return new InvoiceDueDate(startDate, SOURCE_CONTRACT_START);
        }
        return new InvoiceDueDate(due, SOURCE_START_DATE);
    }
}
