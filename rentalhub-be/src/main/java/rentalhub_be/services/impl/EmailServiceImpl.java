package rentalhub_be.services.impl;

import jakarta.mail.SendFailedException;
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
                        "Email không tồn tại hoặc không thể nhận thư. Vui lòng kiểm tra lại địa chỉ email.",
                        HttpStatus.BAD_REQUEST);
            }
            throw new AppException(ErrorCode.AUTH_EMAIL_SEND_FAILED,
                    "Không gửi được email xác minh. Vui lòng thử lại sau.", HttpStatus.SERVICE_UNAVAILABLE);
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
}
