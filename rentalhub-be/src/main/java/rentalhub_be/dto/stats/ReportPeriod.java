package rentalhub_be.dto.stats;

import java.time.LocalDate;

/**
 * Kỳ báo cáo đang xem trên dashboard. Ngày {@code to} là ngày cuối cùng được
 * tính (bao gồm cả ngày này).
 */
public record ReportPeriod(LocalDate from, LocalDate to) {
}