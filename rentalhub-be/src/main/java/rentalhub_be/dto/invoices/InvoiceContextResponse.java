package rentalhub_be.dto.invoices;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Dữ liệu mở form tạo hóa đơn cho một phòng/kỳ: tiền thuê theo hợp đồng,
 * điện nước đã lưu (nếu có), tổng và hạn thanh toán tự tính; kèm hóa đơn đã
 * tồn tại của kỳ để UI khóa form.
 */
public record InvoiceContextResponse(
        Long roomId,
        String roomName,
        Long hostelId,
        String hostelName,
        Long contractId,
        String contractStatus,
        Long renterId,
        String renterName,
        String renterPhone,
        String renterEmail,
        Integer periodMonth,
        Integer periodYear,
        BigDecimal rentAmount,
        BigDecimal electricityAmount,
        BigDecimal waterAmount,
        Long utilityBillId,
        boolean utilityCalculated,
        boolean noChargeConfirmed,
        BigDecimal totalAmount,
        LocalDate dueDate,
        String dueDateSource,
        Long existingInvoiceId,
        String existingInvoiceStatus) {
}
