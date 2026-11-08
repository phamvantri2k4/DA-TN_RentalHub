package rentalhub_be.services.impl;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import rentalhub_be.services.NotificationEmailService;

/**
 * Gửi email thông báo sự kiện — dùng chung JavaMailSender với EmailServiceImpl.
 * Async + bắt mọi MailException: lỗi email không được làm hỏng luồng nghiệp vụ.
 */
@Service
public class NotificationEmailServiceImpl implements NotificationEmailService {

    private static final Logger logger = LoggerFactory.getLogger(NotificationEmailServiceImpl.class);

    private final JavaMailSender mailSender;
    private final String from;

    public NotificationEmailServiceImpl(JavaMailSender mailSender, @Value("${app.mail.from}") String from) {
        this.mailSender = mailSender;
        this.from = from;
    }

    @Async
    @Override
    public void sendNotificationEmail(String toEmail, String subject, String body) {
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(from);
            message.setTo(toEmail);
            message.setSubject("[RentalHub] " + subject);
            message.setText(body);
            mailSender.send(message);
        } catch (Exception exception) {
            logger.error("Không gửi được email thông báo tới {}", toEmail, exception);
        }
    }
}
