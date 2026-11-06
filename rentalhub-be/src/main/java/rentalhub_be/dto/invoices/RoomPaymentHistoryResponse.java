package rentalhub_be.dto.invoices;

import java.util.List;

/**
 * Lịch sử thanh toán tiền phòng của một phòng — gom mọi lần ghi nhận payment
 * trên các hóa đơn của phòng, mới nhất trước; mỗi hóa đơn có kỳ và trạng thái riêng.
 */
public record RoomPaymentHistoryResponse(
        Long roomId,
        String roomName,
        List<RoomInvoicePaymentHistoryResponse> invoices) {
}
