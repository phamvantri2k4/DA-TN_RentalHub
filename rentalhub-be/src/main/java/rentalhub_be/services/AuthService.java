package rentalhub_be.services;

import rentalhub_be.dto.auth.ChangePasswordRequest;
import rentalhub_be.dto.auth.ForgotPasswordRequest;
import rentalhub_be.dto.auth.LoginRequest;
import rentalhub_be.dto.auth.LoginResponse;
import rentalhub_be.dto.auth.OtpChallengeResponse;
import rentalhub_be.dto.auth.OtpVerifyRequest;
import rentalhub_be.dto.auth.RefreshResponse;
import rentalhub_be.dto.auth.RefreshTokenRequest;
import rentalhub_be.dto.auth.RegisterRequest;
import rentalhub_be.dto.auth.ResetPasswordRequest;
import rentalhub_be.dto.users.UserResponse;

public interface AuthService {

    OtpChallengeResponse register(RegisterRequest request);

    void verifyRegistrationOtp(OtpVerifyRequest request);

    OtpChallengeResponse resendRegistrationOtp(String email);

    OtpChallengeResponse forgotPassword(ForgotPasswordRequest request);

    void verifyPasswordResetOtp(OtpVerifyRequest request);

    OtpChallengeResponse resendPasswordResetOtp(String email);

    void resetPassword(ResetPasswordRequest request);

    OtpChallengeResponse changePassword(Long accountId, ChangePasswordRequest request);

    void verifyChangePasswordOtp(OtpVerifyRequest request);

    OtpChallengeResponse resendChangePasswordOtp(Long accountId);

    LoginResponse login(LoginRequest request);

    RefreshResponse refresh(RefreshTokenRequest request);

    void logout(RefreshTokenRequest request);

    UserResponse me(Long accountId);
}
