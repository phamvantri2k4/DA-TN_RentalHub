package rentalhub_be.controllers;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import rentalhub_be.common.response.SuccessResponse;
import rentalhub_be.config.AuthPrincipal;
import rentalhub_be.dto.auth.ChangePasswordRequest;
import rentalhub_be.dto.auth.ForgotPasswordRequest;
import rentalhub_be.dto.auth.LoginRequest;
import rentalhub_be.dto.auth.LoginResponse;
import rentalhub_be.dto.auth.OtpChallengeResponse;
import rentalhub_be.dto.auth.OtpVerifyRequest;
import rentalhub_be.dto.auth.RegisterRequest;
import rentalhub_be.dto.auth.RefreshResponse;
import rentalhub_be.dto.auth.RefreshTokenRequest;
import rentalhub_be.dto.auth.ResendOtpRequest;
import rentalhub_be.dto.auth.ResetPasswordRequest;
import rentalhub_be.dto.auth.UserProfile;
import rentalhub_be.services.AuthService;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public ResponseEntity<SuccessResponse<LoginResponse>> login(@Valid @RequestBody LoginRequest request) {
        LoginResponse result = authService.login(request);
        return ResponseEntity.ok(SuccessResponse.ok("Đăng nhập thành công", result));
    }

    @GetMapping("/me")
    public ResponseEntity<SuccessResponse<UserProfile>> me(Authentication authentication) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        return ResponseEntity.ok(SuccessResponse.ok(authService.me(principal.accountId())));
    }

    @PostMapping("/refresh")
    public ResponseEntity<SuccessResponse<RefreshResponse>> refresh(
            @Valid @RequestBody RefreshTokenRequest request) {
        RefreshResponse result = authService.refresh(request);
        return ResponseEntity.ok(SuccessResponse.ok("Cấp lại access token thành công", result));
    }

    @PostMapping("/logout")
    public ResponseEntity<SuccessResponse<Void>> logout(@Valid @RequestBody RefreshTokenRequest request) {
        authService.logout(request);
        return ResponseEntity.ok(SuccessResponse.ok("Đăng xuất thành công", null));
    }

    @PostMapping("/register")
    public ResponseEntity<SuccessResponse<OtpChallengeResponse>> register(
            @Valid @RequestBody RegisterRequest request) {
        OtpChallengeResponse result = authService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(SuccessResponse.created("OTP đã được gửi đến email đăng ký", result));
    }

    @PostMapping("/verify-registration-otp")
    public ResponseEntity<SuccessResponse<Void>> verifyRegistrationOtp(
            @Valid @RequestBody OtpVerifyRequest request) {
        authService.verifyRegistrationOtp(request);
        return ResponseEntity.ok(SuccessResponse.ok("Xác minh tài khoản thành công. Bạn có thể đăng nhập.", null));
    }

    @PostMapping("/resend-registration-otp")
    public ResponseEntity<SuccessResponse<OtpChallengeResponse>> resendRegistrationOtp(
            @Valid @RequestBody ResendOtpRequest request) {
        OtpChallengeResponse result = authService.resendRegistrationOtp(request.getEmail());
        return ResponseEntity.ok(SuccessResponse.ok("OTP mới đã được gửi đến email", result));
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<SuccessResponse<OtpChallengeResponse>> forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request) {
        OtpChallengeResponse result = authService.forgotPassword(request);
        return ResponseEntity.ok(SuccessResponse.ok("OTP đặt lại mật khẩu đã được gửi đến email", result));
    }

    @PostMapping("/verify-reset-otp")
    public ResponseEntity<SuccessResponse<Void>> verifyResetOtp(
            @Valid @RequestBody OtpVerifyRequest request) {
        authService.verifyPasswordResetOtp(request);
        return ResponseEntity.ok(SuccessResponse.ok("OTP hợp lệ. Vui lòng đặt mật khẩu mới.", null));
    }

    @PostMapping("/resend-reset-otp")
    public ResponseEntity<SuccessResponse<OtpChallengeResponse>> resendResetOtp(
            @Valid @RequestBody ResendOtpRequest request) {
        OtpChallengeResponse result = authService.resendPasswordResetOtp(request.getEmail());
        return ResponseEntity.ok(SuccessResponse.ok("OTP mới đã được gửi đến email", result));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<SuccessResponse<Void>> resetPassword(
            @Valid @RequestBody ResetPasswordRequest request) {
        authService.resetPassword(request);
        return ResponseEntity.ok(SuccessResponse.ok(
                "Đặt lại mật khẩu thành công. Bạn có thể đăng nhập bằng mật khẩu mới.", null));
    }

    @PostMapping("/change-password")
    public ResponseEntity<SuccessResponse<OtpChallengeResponse>> changePassword(Authentication authentication,
            @Valid @RequestBody ChangePasswordRequest request) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        OtpChallengeResponse result = authService.changePassword(principal.accountId(), request);
        return ResponseEntity.ok(SuccessResponse.ok("OTP đổi mật khẩu đã được gửi đến email của bạn", result));
    }

    @PostMapping("/change-password/verify")
    public ResponseEntity<SuccessResponse<Void>> verifyChangePasswordOtp(
            @Valid @RequestBody OtpVerifyRequest request) {
        authService.verifyChangePasswordOtp(request);
        return ResponseEntity.ok(SuccessResponse.ok(
                "Đổi mật khẩu thành công. Vui lòng đăng nhập lại bằng mật khẩu mới.", null));
    }

    @PostMapping("/change-password/resend")
    public ResponseEntity<SuccessResponse<OtpChallengeResponse>> resendChangePasswordOtp(
            Authentication authentication) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        OtpChallengeResponse result = authService.resendChangePasswordOtp(principal.accountId());
        return ResponseEntity.ok(SuccessResponse.ok("OTP mới đã được gửi đến email", result));
    }
}
