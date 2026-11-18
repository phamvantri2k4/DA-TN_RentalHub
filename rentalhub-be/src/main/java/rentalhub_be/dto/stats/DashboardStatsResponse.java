package rentalhub_be.dto.stats;

import java.math.BigDecimal;

/**
 * Bộ chỉ số tổng quan dashboard, tách thành 5 nhóm: người dùng, phòng, tin đăng,
 * hợp đồng, thanh toán. Số lượng theo trạng thái để vẽ breakdown;
 * thanh toán cộng tiền theo từng trạng thái invoice + payment thành công.
 */
public record DashboardStatsResponse(
        UserStats users,
        RoomStats rooms,
        ListingStats listings,
        ContractStats contracts,
        PaymentStats payments,
        ReportStats report) {

    public record UserStats(
            long total,
            long active,
            long locked,
            long admins,
            long owners,
            long renters,
            long newThisMonth) {
    }

    public record RoomStats(long total, long available, long rented, long unavailable) {
    }

    public record ListingStats(long total, long pendingReview, long published, long rented, long hidden, long rejected) {
    }

    public record ContractStats(long total, long draft, long pendingSignature, long active,
            long completed, long cancelled, long terminated) {
    }

    public record PaymentStats(
            long pendingInvoices,
            long unpaidInvoices,
            long paidInvoices,
            long overdueInvoices,
            BigDecimal collectedAmount,
            BigDecimal outstandingAmount) {
    }
}
