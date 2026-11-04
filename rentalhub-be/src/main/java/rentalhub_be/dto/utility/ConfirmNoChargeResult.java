package rentalhub_be.dto.utility;

/**
 * Kết quả xác nhận kỳ không phát sinh điện nước: bản ghi tổng 0 đã xác nhận và
 * hóa đơn chờ (nếu có) đã được phát hành kèm trạng thái/email.
 */
public record ConfirmNoChargeResult(
        UtilityBillResponse utilityBill,
        Long invoiceId,
        String invoiceStatus) {
}
