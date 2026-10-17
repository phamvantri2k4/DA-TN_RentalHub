package rentalhub_be.services;

import rentalhub_be.dto.auth.OtpChallengeResponse;
import rentalhub_be.dto.auth.OtpVerifyRequest;
import rentalhub_be.dto.auth.RegisterRequest;

public interface AuthService {

    OtpChallengeResponse register(RegisterRequest request);

    void verifyRegistrationOtp(OtpVerifyRequest request);

    OtpChallengeResponse resendRegistrationOtp(String email);
}
