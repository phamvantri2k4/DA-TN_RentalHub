package rentalhub_be.dto.stats;

import java.math.BigDecimal;
import java.util.List;

/**
 * Số liệu báo cáo theo kỳ (tháng/ngày) cho dashboard. Khác với các chỉ số tồn
 * kho hiện tại (phòng trống, tin đăng...), toàn bộ số ở đây chỉ tính trong
 * khoảng {@link ReportPeriod} đang chọn. Kèm số của kỳ trước cùng độ dài để
 * giao diện so sánh tăng/giảm, và chuỗi 12 tháng gần nhất cho biểu đồ.
 */
public record ReportStats(
        ReportPeriod period,
        BigDecimal collectedAmount,
        BigDecimal invoicedAmount,
        BigDecimal outstandingAmount,
        long paidInvoices,
        long unpaidInvoices,
        long overdueInvoices,
        long newContracts,
        long newRentalRequests,
        long newUsers,
        BigDecimal previousCollectedAmount,
        BigDecimal previousInvoicedAmount,
        long previousNewContracts,
        long previousNewRentalRequests,
        long previousNewUsers,
        List<MonthlyRevenuePoint> monthlyRevenue) {
}