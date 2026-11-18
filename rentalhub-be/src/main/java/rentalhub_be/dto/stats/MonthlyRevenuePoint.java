package rentalhub_be.dto.stats;

import java.math.BigDecimal;

/**
 * Một điểm trên biểu đồ doanh thu theo tháng. {@code month} có dạng
 * {@code yyyy-MM}; {@code collected} là tiền thực nhận, {@code invoiced} là
 * tiền phát sinh theo hóa đơn trong tháng đó.
 */
public record MonthlyRevenuePoint(String month, BigDecimal collected, BigDecimal invoiced) {
}