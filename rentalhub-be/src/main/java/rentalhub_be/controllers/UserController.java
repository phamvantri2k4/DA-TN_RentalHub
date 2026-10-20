package rentalhub_be.controllers;

import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import rentalhub_be.common.constant.AccountStatus;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.common.response.SuccessResponse;
import rentalhub_be.common.specification.SearchRequest;
import rentalhub_be.config.AuthPrincipal;
import rentalhub_be.dto.auth.OtpChallengeResponse;
import rentalhub_be.dto.auth.OtpVerifyRequest;
import rentalhub_be.dto.auth.ResendOtpRequest;
import rentalhub_be.dto.users.CreateUserRequest;
import rentalhub_be.dto.users.ResetUserPasswordRequest;
import rentalhub_be.dto.users.UpdateUserRequest;
import rentalhub_be.dto.users.UpdateUserStatusRequest;
import rentalhub_be.dto.users.UserResponse;
import rentalhub_be.dto.users.UserUpdateProfileRequest;
import rentalhub_be.dto.users.UserUpdateProfileResponse;
import rentalhub_be.services.AvatarStorageService;
import rentalhub_be.services.UserService;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;
    private final AvatarStorageService avatarStorageService;

    public UserController(UserService userService, AvatarStorageService avatarStorageService) {
        this.userService = userService;
        this.avatarStorageService = avatarStorageService;
    }

    @PostMapping("/search")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SuccessResponse<PageResponse<UserResponse>>> searchUsers(
            @RequestBody SearchRequest request,
            @PageableDefault(size = 10) Pageable pageable) {
        PageResponse<UserResponse> users = userService.searchUsers(request, pageable);
        return ResponseEntity.ok(SuccessResponse.ok("Lấy danh sách người dùng thành công", users));
    }

    @GetMapping("/me")
    public ResponseEntity<SuccessResponse<UserResponse>> myProfile(Authentication authentication) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        UserResponse result = userService.getMyProfile(principal.accountId());
        return ResponseEntity.ok(SuccessResponse.ok("Lấy thông tin cá nhân thành công", result));
    }

    @PatchMapping("/me")
    public ResponseEntity<SuccessResponse<UserUpdateProfileResponse>> updateMyProfile(
            Authentication authentication,
            @Valid @RequestBody UserUpdateProfileRequest request) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        UserUpdateProfileResponse result = userService.updateMyProfile(principal.accountId(), request);
        String message = result.emailChange() != null
                ? "Thông tin đã được lưu. Vui lòng xác thực mã OTP gửi tới email mới."
                : "Cập nhật thông tin cá nhân thành công";
        return ResponseEntity.ok(SuccessResponse.ok(message, result));
    }

    @PostMapping(value = "/me/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<SuccessResponse<UserResponse>> updateMyAvatar(
            Authentication authentication,
            @RequestParam(value = "file", required = false) MultipartFile file) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        UserResponse result = userService.updateMyAvatar(principal.accountId(), file);
        return ResponseEntity.ok(SuccessResponse.ok("Cập nhật ảnh đại diện thành công", result));
    }

    @DeleteMapping("/me/avatar")
    public ResponseEntity<SuccessResponse<UserResponse>> removeMyAvatar(Authentication authentication) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        UserResponse result = userService.removeMyAvatar(principal.accountId());
        return ResponseEntity.ok(SuccessResponse.ok("Đã xoá ảnh đại diện", result));
    }

    @DeleteMapping("/me")
    public ResponseEntity<SuccessResponse<Void>> requestMyAccountDeletion(Authentication authentication) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        userService.requestMyAccountDeletion(principal.accountId());
        return ResponseEntity.ok(SuccessResponse.ok(
                "Đã ghi nhận yêu cầu xoá tài khoản. Tài khoản sẽ bị xoá vĩnh viễn sau 30 ngày; đăng nhập lại trong thời gian này để khôi phục.",
                null));
    }

    @PostMapping("/me/avatar/prewarm")
    public ResponseEntity<SuccessResponse<Void>> prewarmAvatarUpload() {
        avatarStorageService.prewarm();
        return ResponseEntity.ok(SuccessResponse.ok("Sẵn sàng nhận ảnh đại diện", null));
    }

    @PostMapping("/me/email-change/verify")
    public ResponseEntity<SuccessResponse<UserResponse>> verifyEmailChange(
            Authentication authentication,
            @Valid @RequestBody OtpVerifyRequest request) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        UserResponse result = userService.verifyEmailChange(principal.accountId(), request);
        return ResponseEntity.ok(SuccessResponse.ok("Xác thực email mới thành công", result));
    }

    @PostMapping("/me/email-change/resend")
    public ResponseEntity<SuccessResponse<OtpChallengeResponse>> resendEmailChangeOtp(
            Authentication authentication,
            @Valid @RequestBody ResendOtpRequest request) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        OtpChallengeResponse result = userService.resendEmailChangeOtp(principal.accountId(), request.email());
        return ResponseEntity.ok(SuccessResponse.ok("Đã gửi lại mã OTP xác thực email mới", result));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SuccessResponse<OtpChallengeResponse>> createUser(
            @Valid @RequestBody CreateUserRequest request) {
        OtpChallengeResponse result = userService.createUser(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(SuccessResponse.created("OTP xác nhận tạo tài khoản đã được gửi đến email người dùng", result));
    }

    @PostMapping("/creation/verify")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SuccessResponse<UserResponse>> verifyUserCreation(
            @Valid @RequestBody OtpVerifyRequest request) {
        UserResponse result = userService.verifyUserCreation(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(SuccessResponse.created("Tạo tài khoản người dùng thành công", result));
    }

    @PostMapping("/creation/resend")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SuccessResponse<OtpChallengeResponse>> resendUserCreationOtp(
            @Valid @RequestBody ResendOtpRequest request) {
        OtpChallengeResponse result = userService.resendUserCreationOtp(request.email());
        return ResponseEntity.ok(SuccessResponse.ok("OTP xác nhận tạo tài khoản mới đã được gửi đến email", result));
    }

    @GetMapping("/{accountId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SuccessResponse<UserResponse>> getUserDetail(@PathVariable Long accountId) {
        UserResponse result = userService.getUserDetail(accountId);
        return ResponseEntity.ok(SuccessResponse.ok("Lấy thông tin người dùng thành công", result));
    }

    @PatchMapping("/{accountId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SuccessResponse<UserResponse>> updateUser(
            @PathVariable Long accountId,
            @Valid @RequestBody UpdateUserRequest request) {
        UserResponse result = userService.updateUser(accountId, request);
        return ResponseEntity.ok(SuccessResponse.ok("Cập nhật thông tin người dùng thành công", result));
    }

    @PatchMapping("/{accountId}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SuccessResponse<UserResponse>> updateUserStatus(
            @PathVariable Long accountId,
            @Valid @RequestBody UpdateUserStatusRequest request) {
        UserResponse result = userService.updateUserStatus(accountId, request);
        String message = AccountStatus.ACTIVE.equals(result.status())
                ? "Đã kích hoạt tài khoản người dùng"
                : "Đã vô hiệu hoá tài khoản người dùng";
        return ResponseEntity.ok(SuccessResponse.ok(message, result));
    }

    @PatchMapping("/{accountId}/password")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SuccessResponse<UserResponse>> resetUserPassword(
            @PathVariable Long accountId,
            @Valid @RequestBody ResetUserPasswordRequest request) {
        UserResponse result = userService.resetUserPassword(accountId, request);
        return ResponseEntity.ok(SuccessResponse.ok("Đặt lại mật khẩu người dùng thành công", result));
    }

    @DeleteMapping("/{accountId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SuccessResponse<Void>> deleteUser(@PathVariable Long accountId) {
        userService.deleteUser(accountId);
        return ResponseEntity.ok(SuccessResponse.ok("Xoá người dùng thành công", null));
    }
}
