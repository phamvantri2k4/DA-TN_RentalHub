package rentalhub_be.dto.stats;

import java.math.BigDecimal;

/**
 * Bộ chỉ số dashboard cho chủ trọ: quy mô nhà trọ/phòng, tình trạng phòng,
 * tin đăng, hợp đồng đang hiệu lực, công nợ hóa đơn và yêu cầu thuê chờ xử lý.
 */
public record OwnerStatsResponse(
        long hostels,
        long rooms,
        long availableRooms,
        long rentedRooms,
        long unpublishedListings,
        long publishedListings,
        long activeContracts,
        long pendingRentalRequests,
        BigDecimal outstandingInvoices,
        BigDecimal collectedPayments,
        ReportStats report) {
}
