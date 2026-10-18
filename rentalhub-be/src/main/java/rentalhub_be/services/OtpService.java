package rentalhub_be.services;

import java.util.Optional;
import rentalhub_be.dto.otp.OtpPurpose;
import rentalhub_be.dto.otp.OtpSession;

public interface OtpService {

    OtpSession issue(OtpPurpose purpose, String target, Object payload);

    Optional<OtpSession> findFirst(OtpPurpose purpose, String target);

    Object verify(OtpPurpose purpose, String tempToken, String otpCode, String retryHint);

    String resend(OtpPurpose purpose, String tempToken);

    void consume(String tempToken);

    OtpSession resendByTarget(OtpPurpose purpose, String target, String notFoundMessage);
}
