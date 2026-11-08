package rentalhub_be.services;

/**
 * Email thông báo gửi kèm khi có sự kiện quan trọng (báo cáo được xử lý,
 * tin đăng bị ẩn...). Gửi bất đồng bộ, lỗi gửi không ảnh hưởng luồng chính.
 */
public interface NotificationEmailService {

    /** Gửi email thông báo chung — subject/text do caller xây dựng. */
    void sendNotificationEmail(String toEmail, String subject, String body);
}
