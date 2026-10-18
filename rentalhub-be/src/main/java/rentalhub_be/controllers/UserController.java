package rentalhub_be.controllers;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import rentalhub_be.common.response.SuccessResponse;
import rentalhub_be.config.AuthPrincipal;
import rentalhub_be.dto.auth.OtpChallengeResponse;
import rentalhub_be.dto.auth.OtpVerifyRequest;
import rentalhub_be.dto.auth.ResendOtpRequest;
import rentalhub_be.dto.user.PatchProfileRequest;
import rentalhub_be.dto.user.UpdateProfileResponse;
import rentalhub_be.dto.user.UserProfileDetail;
import rentalhub_be.services.UserService;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/me")
    public ResponseEntity<SuccessResponse<UserProfileDetail>> myProfile(Authentication authentication) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        UserProfileDetail result = userService.getMyProfile(principal.accountId());
        return ResponseEntity.ok(SuccessResponse.ok("Lấy thông tin cá nhân thành công", result));
    }

    @PatchMapping("/me")
    public ResponseEntity<SuccessResponse<UpdateProfileResponse>> updateMyProfile(
            Authentication authentication,
            @Valid @RequestBody PatchProfileRequest request) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        UpdateProfileResponse result = userService.updateMyProfile(principal.accountId(), request);
        String message = result.emailChange() != null
                ? "Thông tin đã được lưu. Vui lòng xác thực mã OTP gửi tới email mới."
                : "Cập nhật thông tin cá nhân thành công";
        return ResponseEntity.ok(SuccessResponse.ok(message, result));
    }

    @PostMapping("/me/email-change/verify")
    public ResponseEntity<SuccessResponse<UserProfileDetail>> verifyEmailChange(
            Authentication authentication,
            @Valid @RequestBody OtpVerifyRequest request) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        UserProfileDetail result = userService.verifyEmailChange(principal.accountId(), request);
        return ResponseEntity.ok(SuccessResponse.ok("Xác thực email mới thành công", result));
    }

    @PostMapping("/me/email-change/resend")
    public ResponseEntity<SuccessResponse<OtpChallengeResponse>> resendEmailChangeOtp(
            Authentication authentication,
            @Valid @RequestBody ResendOtpRequest request) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        OtpChallengeResponse result = userService.resendEmailChangeOtp(principal.accountId(), request.getEmail());
        return ResponseEntity.ok(SuccessResponse.ok("Đã gửi lại mã OTP xác thực email mới", result));
    }
}
