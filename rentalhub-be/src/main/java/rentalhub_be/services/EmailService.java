package rentalhub_be.services;

import java.math.BigDecimal;
import java.time.LocalDate;

public interface EmailService {

    void sendOtpEmail(String toEmail, String otpCode, String subject);

    void sendOtpEmailAsync(String toEmail, String otpCode, String subject);

    /** Dữ liệu email hóa đơn gửi người thuê khi hóa đơn được phát hành. */
    record InvoiceIssuedPayload(
            String renterName,
            String hostelName,
            String roomName,
            Integer periodMonth,
            Integer periodYear,
            BigDecimal totalAmount,
            LocalDate dueDate,
            String invoiceLink) {
    }

    /** Dữ liệu email nhắc chủ trọ ghi điện nước trước hạn 3 ngày. */
    record OwnerUtilityReminderPayload(
            String ownerName,
            String hostelName,
            String roomName,
            Integer periodMonth,
            Integer periodYear,
            String dueDateText,
            String roomLink) {
    }

    /** Dữ liệu email nhắc người thuê thanh toán hóa đơn đã quá hạn. */
    record RenterOverdueReminderPayload(
            String renterName,
            String hostelName,
            String roomName,
            Integer periodMonth,
            Integer periodYear,
            BigDecimal totalAmount,
            LocalDate dueDate,
            String invoiceLink) {
    }

    void sendInvoiceIssuedEmail(String toEmail, InvoiceIssuedPayload payload);

    void sendOwnerUtilityReminderEmail(String toEmail, OwnerUtilityReminderPayload payload);

    void sendRenterOverdueReminderEmail(String toEmail, RenterOverdueReminderPayload payload);

    /**
     * Dữ liệu email cảnh báo chủ trọ về một hóa đơn đã quá hạn của người thuê.
     * {@code paidAmount}/{@code remainingAmount} là số đã trả và số còn nợ;
     * {@code alertLevelDays} là mốc cảnh báo đang gửi (0/3/7/15).
     */
    record OwnerOverdueInvoiceAlertPayload(
            String ownerName,
            String renterName,
            String hostelName,
            String roomName,
            String invoiceCode,
            Integer periodMonth,
            Integer periodYear,
            BigDecimal totalAmount,
            BigDecimal paidAmount,
            BigDecimal remainingAmount,
            LocalDate dueDate,
            long daysOverdue,
            int alertLevelDays,
            String invoiceLink) {
    }

    void sendOwnerOverdueInvoiceAlertEmail(
            String toEmail, OwnerOverdueInvoiceAlertPayload payload);
}
