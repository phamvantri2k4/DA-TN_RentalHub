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

    void sendInvoiceIssuedEmail(String toEmail, InvoiceIssuedPayload payload);

    void sendOwnerUtilityReminderEmail(String toEmail, OwnerUtilityReminderPayload payload);
}
