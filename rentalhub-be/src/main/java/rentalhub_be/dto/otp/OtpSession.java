package rentalhub_be.dto.otp;

public record OtpSession(String tempToken, String otpCode) {
}
