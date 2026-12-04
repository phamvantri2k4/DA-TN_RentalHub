package rentalhub_be.dto.invoices;

import java.math.BigDecimal;
import java.util.List;

/**
 * Bảng thu tiền một tháng của chủ trọ: mỗi phòng đang thuê là một dòng kèm
 * trạng thái hóa đơn của kỳ, để chủ trọ nhìn một lần là biết phòng nào đã thu,
 * phòng nào còn nợ mà không phải mở chi tiết từng phòng.
 */
public record InvoicePeriodOverviewResponse(
        int month,
        int year,
        BigDecimal paidTotal,
        BigDecimal unpaidTotal,
        BigDecimal overdueTotal,
        long paidRooms,
        long unpaidRooms,
        long overdueRooms,
        long pendingRooms,
        long emptyRooms,
        List<InvoicePeriodRoomResponse> rooms) {
}
