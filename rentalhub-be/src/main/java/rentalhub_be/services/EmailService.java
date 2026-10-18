package rentalhub_be.services;

public interface EmailService {

    void sendOtpEmail(String toEmail, String otpCode, String subject);

    void sendOtpEmailAsync(String toEmail, String otpCode, String subject);
}
