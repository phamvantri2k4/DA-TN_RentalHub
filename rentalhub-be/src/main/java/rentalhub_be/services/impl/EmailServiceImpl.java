package rentalhub_be.services.impl;

import jakarta.mail.SendFailedException;
import java.math.BigDecimal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.services.EmailService;

@Service
public class EmailServiceImpl implements EmailService {

    private static final Logger logger = LoggerFactory.getLogger(EmailServiceImpl.class);

    private final JavaMailSender mailSender;
    private final String from;
    private final int otpExpirationMinutes;

    public EmailServiceImpl(JavaMailSender mailSender, @Value("${app.mail.from}") String from,
            @Value("${app.otp.expiration-minutes}") int otpExpirationMinutes) {
        this.mailSender = mailSender;
        this.from = from;
        this.otpExpirationMinutes = otpExpirationMinutes;
    }

    @Override
    public void sendOtpEmail(String toEmail, String otpCode, String subject) {
        sendOtpMessage(buildOtpMessage(toEmail, otpCode, subject));
    }

    @Async
    @Override
    public void sendOtpEmailAsync(String toEmail, String otpCode, String subject) {
        try {
            sendOtpMessage(buildOtpMessage(toEmail, otpCode, subject));
        } catch (AppException exception) {
            logger.error("Không gửi được email OTP tới {}", toEmail, exception);
        }
    }

    private SimpleMailMessage buildOtpMessage(String toEmail, String otpCode, String subject) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(toEmail);
        message.setSubject("[RentalHub] " + subject);
        message.setText("Mã OTP của bạn là: " + otpCode
                + "\n\nMã có hiệu lực trong " + otpExpirationMinutes + " phút."
                + "\nKhông chia sẻ mã này với bất kỳ ai.");
        return message;
    }

    private void sendOtpMessage(SimpleMailMessage message) {
        try {
            mailSender.send(message);
        } catch (MailException exception) {
            if (isRecipientRejected(exception)) {
                throw new AppException(ErrorCode.AUTH_EMAIL_UNDELIVERABLE,
                        "Email không thể nhận thư.", HttpStatus.BAD_REQUEST);
            }
            throw new AppException(ErrorCode.AUTH_EMAIL_SEND_FAILED,
                    "Không gửi được email xác minh.", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    private boolean isRecipientRejected(MailException exception) {
        if (exception instanceof MailSendException mailSendException
                && mailSendException.getMessageExceptions() != null) {
            for (Exception sendError : mailSendException.getMessageExceptions()) {
                if (sendError instanceof SendFailedException sendFailedException
                        && sendFailedException.getInvalidAddresses() != null
                        && sendFailedException.getInvalidAddresses().length > 0) {
                    return true;
                }
            }
        }
        return false;
    }

    private static final java.time.format.DateTimeFormatter INVOICE_DATE_FORMAT =
            java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy");

    @Override
    public void sendInvoiceIssuedEmail(String toEmail, InvoiceIssuedPayload payload) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(toEmail);
        message.setSubject("[RentalHub] Hóa đơn tháng " + payload.periodMonth() + "/"
                + payload.periodYear() + " - " + payload.roomName());
        StringBuilder text = new StringBuilder();
        text.append("Xin chào ").append(payload.renterName()).append(",\n\n");
        text.append("Hóa đơn tháng ").append(payload.periodMonth()).append("/")
                .append(payload.periodYear()).append(" cho phòng ")
                .append(payload.roomName()).append(" (").append(payload.hostelName())
                .append(") đã được phát hành.\n");
        if (payload.totalAmount() != null) {
            text.append("Số tiền: ").append(payload.totalAmount().toPlainString())
                    .append(" VNĐ\n");
        }
        if (payload.dueDate() != null) {
            text.append("Hạn thanh toán: ")
                    .append(payload.dueDate().format(INVOICE_DATE_FORMAT)).append("\n");
        }
        if (payload.invoiceLink() != null) {
            text.append("\nXem chi tiết và thanh toán: ").append(payload.invoiceLink()).append("\n");
        }
        text.append("\nTrân trọng,\nRentalHub");
        message.setText(text.toString());
        sendOtpMessage(message);
    }

    @Override
    public void sendOwnerUtilityReminderEmail(String toEmail, OwnerUtilityReminderPayload payload) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(toEmail);
        message.setSubject("[RentalHub] Nhắc ghi điện nước tháng " + payload.periodMonth() + "/"
                + payload.periodYear() + " - " + payload.roomName());
        StringBuilder text = new StringBuilder();
        text.append("Xin chào ").append(payload.ownerName()).append(",\n\n");
        text.append("Hóa đơn tháng ").append(payload.periodMonth()).append("/")
                .append(payload.periodYear()).append(" của phòng ")
                .append(payload.roomName()).append(" (").append(payload.hostelName())
                .append(") sẽ đến hạn vào ").append(payload.dueDateText()).append(".\n");
        text.append("Phòng chưa có dữ liệu điện nước của kỳ này. ")
                .append("Vui lòng ghi chỉ số điện nước để hóa đơn được phát hành cho người thuê.\n");
        if (payload.roomLink() != null) {
            text.append("\nNhập chỉ số tại: ").append(payload.roomLink()).append("\n");
        }
        text.append("\nTrân trọng,\nRentalHub");
        message.setText(text.toString());
        sendOtpMessage(message);
    }

    @Override
    public void sendRenterOverdueReminderEmail(String toEmail, RenterOverdueReminderPayload payload) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(toEmail);
        message.setSubject("[RentalHub] Nhắc thanh toán hóa đơn tháng " + payload.periodMonth()
                + "/" + payload.periodYear() + " - " + payload.roomName());
        StringBuilder text = new StringBuilder();
        text.append("Xin chào ").append(payload.renterName()).append(",\n\n");
        text.append("Hóa đơn tháng ").append(payload.periodMonth()).append("/")
                .append(payload.periodYear()).append(" cho phòng ")
                .append(payload.roomName()).append(" (").append(payload.hostelName())
                .append(") đã quá hạn thanh toán");
        if (payload.dueDate() != null) {
            text.append(" (hạn ").append(payload.dueDate().format(INVOICE_DATE_FORMAT))
                    .append(")");
        }
        text.append(".\n");
        if (payload.totalAmount() != null) {
            text.append("Số tiền cần thanh toán: ").append(payload.totalAmount().toPlainString())
                    .append(" VNĐ\n");
        }
        text.append("Vui lòng thanh toán sớm. Nếu quá hạn kéo dài, chủ trọ sẽ liên hệ ")
                .append("làm việc trực tiếp với bạn.\n");
        if (payload.invoiceLink() != null) {
            text.append("\nXem chi tiết và thanh toán: ").append(payload.invoiceLink()).append("\n");
        }
        text.append("\nTrân trọng,\nRentalHub");
        message.setText(text.toString());
        sendOtpMessage(message);
    }

    @Override
    public void sendOwnerOverdueInvoiceAlertEmail(
            String toEmail, OwnerOverdueInvoiceAlertPayload payload) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(toEmail);
        message.setSubject("[RentalHub] " + ownerAlertTitle(payload.alertLevelDays())
                + " - " + payload.roomName());

        StringBuilder text = new StringBuilder();
        text.append("Xin chào ").append(payload.ownerName()).append(",\n\n");
        text.append("Hóa đơn của người thuê tại phòng ")
                .append(payload.roomName()).append(" (").append(payload.hostelName())
                .append(") đã quá hạn thanh toán.\n\n");
        text.append("Mã hóa đơn: ").append(payload.invoiceCode()).append("\n");
        text.append("Người thuê: ").append(payload.renterName()).append("\n");
        text.append("Kỳ hóa đơn: ").append(payload.periodMonth()).append("/")
                .append(payload.periodYear()).append("\n");
        if (payload.totalAmount() != null) {
            text.append("Tổng tiền hóa đơn: ").append(payload.totalAmount().toPlainString())
                    .append(" VNĐ\n");
        }
        text.append("Đã thanh toán: ")
                .append(formatAmount(payload.paidAmount())).append(" VNĐ\n");
        text.append("Còn nợ: ").append(formatAmount(payload.remainingAmount()))
                .append(" VNĐ\n");
        if (payload.dueDate() != null) {
            text.append("Ngày đến hạn: ")
                    .append(payload.dueDate().format(INVOICE_DATE_FORMAT)).append("\n");
        }
        text.append("Số ngày quá hạn: ").append(payload.daysOverdue()).append(" ngày\n");
        text.append("\n").append(ownerAlertNote(payload.alertLevelDays())).append("\n");
        if (payload.invoiceLink() != null) {
            text.append("\nXem chi tiết hóa đơn: ").append(payload.invoiceLink()).append("\n");
        }
        text.append("\nTrân trọng,\nRentalHub");
        message.setText(text.toString());
        sendOtpMessage(message);
    }

    /** Tiêu đề email theo cấp độ cảnh báo quá hạn. */
    private String ownerAlertTitle(int levelDays) {
        if (levelDays >= 15) {
            return "Cảnh báo nghiêm trọng: công nợ cần xử lý trực tiếp";
        }
        if (levelDays >= 7) {
            return "Cảnh báo công nợ quá hạn nghiêm trọng";
        }
        if (levelDays >= 3) {
            return "Nhắc lại công nợ quá hạn";
        }
        return "Cảnh báo công nợ quá hạn";
    }

    /** Lời nhắc theo cấp độ cảnh báo quá hạn. */
    private String ownerAlertNote(int levelDays) {
        if (levelDays >= 15) {
            return "Hóa đơn đã quá hạn nghiêm trọng. Đề nghị bạn liên hệ và xử lý trực tiếp "
                    + "với người thuê.";
        }
        if (levelDays >= 7) {
            return "Hóa đơn đã quá hạn khá lâu. Vui lòng theo dõi sát và nhắc nhở người thuê "
                    + "thanh toán.";
        }
        return "Vui lòng theo dõi và nhắc nhở người thuê thanh toán hóa đơn.";
    }

    private String formatAmount(BigDecimal amount) {
        return amount == null ? "0" : amount.toPlainString();
    }
}
