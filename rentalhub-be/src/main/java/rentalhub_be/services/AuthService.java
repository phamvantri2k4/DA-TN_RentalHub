package rentalhub_be.services;

import rentalhub_be.dto.auth.ForgotPasswordRequest;
import rentalhub_be.dto.auth.LoginRequest;
import rentalhub_be.dto.auth.LoginResponse;
import rentalhub_be.dto.auth.OtpChallengeResponse;
import rentalhub_be.dto.auth.OtpVerifyRequest;
import rentalhub_be.dto.auth.RefreshResponse;
import rentalhub_be.dto.auth.RefreshTokenRequest;
import rentalhub_be.dto.auth.RegisterRequest;
import rentalhub_be.dto.auth.ResetPasswordRequest;
import rentalhub_be.dto.auth.UserProfile;

public interface AuthService {

    OtpChallengeResponse register(RegisterRequest request);

    void verifyRegistrationOtp(OtpVerifyRequest request);

    OtpChallengeResponse resendRegistrationOtp(String email);

    OtpChallengeResponse forgotPassword(ForgotPasswordRequest request);

    void verifyPasswordResetOtp(OtpVerifyRequest request);

    OtpChallengeResponse resendPasswordResetOtp(String email);

    void resetPassword(ResetPasswordRequest request);

    LoginResponse login(LoginRequest request);

    RefreshResponse refresh(RefreshTokenRequest request);

    void logout(RefreshTokenRequest request);

    UserProfile me(Long accountId);
}
