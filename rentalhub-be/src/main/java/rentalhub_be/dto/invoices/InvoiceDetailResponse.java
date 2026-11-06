package rentalhub_be.dto.invoices;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Chi tiết một hóa đơn cho trang /invoices/:invoiceId (owner hoặc renter). */
public record InvoiceDetailResponse(
        Long id,
        Long contractId,
        Long roomId,
        String roomName,
        Long hostelId,
        String hostelName,
        String hostelAddress,
        String ownerName,
        Long renterId,
        String renterName,
        Integer periodMonth,
        Integer periodYear,
        BigDecimal rentAmount,
        BigDecimal electricityAmount,
        BigDecimal waterAmount,
        BigDecimal totalAmount,
        LocalDateTime issuedAt,
        LocalDate dueDate,
        String status,
        boolean utilityPending,
        String note,
        String paymentReference,
        InvoicePaymentInfo payment,
        InvoiceEmailInfo email,
        LocalDateTime paidAt,
        BigDecimal paidAmount,
        BigDecimal remainingAmount,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
