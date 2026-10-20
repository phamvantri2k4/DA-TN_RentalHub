package rentalhub_be.services.impl;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rentalhub_be.common.constant.AccountStatus;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.config.JwtService;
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
import rentalhub_be.dto.otp.AccountCreationPayload;
import rentalhub_be.dto.otp.ChangePasswordPayload;
import rentalhub_be.dto.otp.OtpPurpose;
import rentalhub_be.dto.otp.OtpSession;
import rentalhub_be.dto.otp.ResetPasswordPayload;
import rentalhub_be.dto.users.UserResponse;
import rentalhub_be.entities.Account;
import rentalhub_be.entities.RefreshToken;
import rentalhub_be.entities.User;
import rentalhub_be.mapper.UserMapper;
import rentalhub_be.repository.RefreshTokenRepository;
import rentalhub_be.services.AccountService;
import rentalhub_be.services.AuthService;
import rentalhub_be.services.EmailService;
import rentalhub_be.services.OtpService;
import rentalhub_be.services.UserService;

@Service
public class AuthServiceImpl implements AuthService {

    private static final int MAX_PASSWORD_BYTES = 72;
    private static final String DUMMY_PASSWORD_HASH = "$2a$10$604iDUoB0zNjFw63h6xMZOl33o7Nk7CUek/dHOVZw9TksvPZlx9Mq";

    private final PasswordEncoder passwordEncoder;
    private final AccountService accountService;
    private final UserService userService;
    private final EmailService emailService;
    private final UserMapper userMapper;
    private final OtpService otpService;
    private final JwtService jwtService;
    private final RefreshTokenRepository refreshTokenRepository;

    public AuthServiceImpl(PasswordEncoder passwordEncoder, AccountService accountService, UserService userService,
            EmailService emailService, UserMapper userMapper, OtpService otpService,
            JwtService jwtService, RefreshTokenRepository refreshTokenRepository) {
        this.passwordEncoder = passwordEncoder;
        this.accountService = accountService;
        this.userService = userService;
        this.emailService = emailService;
        this.userMapper = userMapper;
        this.otpService = otpService;
        this.jwtService = jwtService;
        this.refreshTokenRepository = refreshTokenRepository;
    }

    @Override
    public OtpChallengeResponse register(RegisterRequest dto) {
        if (dto.password().getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new AppException(ErrorCode.AUTH_PASSWORD_TOO_LONG,
                    "Mật khẩu quá dài. Vui lòng chọn mật khẩu ngắn hơn (tối đa 72 bytes, ký tự tiếng Việt chiếm 2-3 bytes).",
                    HttpStatus.BAD_REQUEST);
        }
        String phone = dto.phone() == null || dto.phone().isBlank() ? null : dto.phone().trim();
        String role = dto.role() == null || dto.role().isBlank() ? "RENTER" : dto.role().trim();
        ensureUnique(dto.username(), dto.email(), phone);

        OtpSession session = otpService.issue(OtpPurpose.REGISTER, dto.email(),
                new AccountCreationPayload(dto.username(), dto.fullName(), dto.email(), phone, role,
                        passwordEncoder.encode(dto.password())));
        emailService.sendOtpEmail(dto.email(), session.otpCode(), "Mã OTP Xác Nhận Đăng Ký");

        return new OtpChallengeResponse(session.tempToken());
    }

    @Override
    @Transactional
    public void verifyRegistrationOtp(OtpVerifyRequest dto) {
        AccountCreationPayload payload = (AccountCreationPayload) otpService.verify(OtpPurpose.REGISTER,
                dto.tempToken(), dto.otpCode(), "Vui lòng đăng ký lại.");
        ensureUnique(payload.username(), payload.email(), payload.phone());

        Account account = userMapper.toAccount(payload);
        Account savedAccount = accountService.save(account);
        User user = userMapper.toUser(payload, savedAccount);
        user.setEmailVerifiedAt(LocalDateTime.now());
        userService.save(user);

        otpService.consume(dto.tempToken());
    }

    @Override
    public OtpChallengeResponse resendRegistrationOtp(String email) {
        OtpSession session = otpService.resendByTarget(OtpPurpose.REGISTER, email,
                "Không tìm thấy phiên đăng ký cho email này. Vui lòng đăng ký lại.");

        emailService.sendOtpEmailAsync(email, session.otpCode(), "Mã OTP Xác Nhận Đăng Ký (Gửi lại)");
        return new OtpChallengeResponse(session.tempToken());
    }

    @Override
    public OtpChallengeResponse forgotPassword(ForgotPasswordRequest dto) {
        String email = dto.email().trim();
        User user = userService.findByEmail(email)
                .orElseThrow(() -> new AppException(ErrorCode.AUTH_EMAIL_NOT_FOUND,
                        "Email chưa được đăng ký trong hệ thống.", HttpStatus.NOT_FOUND));

        OtpSession session = otpService.issue(OtpPurpose.RESET_PASSWORD, user.getEmail(),
                new ResetPasswordPayload(user.getAccount().getId()));
        emailService.sendOtpEmail(user.getEmail(), session.otpCode(), "Mã OTP Đặt Lại Mật Khẩu");

        return new OtpChallengeResponse(session.tempToken());
    }

    @Override
    public void verifyPasswordResetOtp(OtpVerifyRequest dto) {
        otpService.verify(OtpPurpose.RESET_PASSWORD, dto.tempToken(), dto.otpCode(),
                "Vui lòng gửi lại yêu cầu quên mật khẩu.");
    }

    @Override
    public OtpChallengeResponse resendPasswordResetOtp(String email) {
        OtpSession session = otpService.resendByTarget(OtpPurpose.RESET_PASSWORD, email.trim(),
                "Không tìm thấy phiên đặt lại mật khẩu cho email này. Vui lòng gửi lại yêu cầu quên mật khẩu.");

        emailService.sendOtpEmailAsync(email.trim(), session.otpCode(), "Mã OTP Đặt Lại Mật Khẩu (Gửi lại)");
        return new OtpChallengeResponse(session.tempToken());
    }

    @Override
    @Transactional
    public void resetPassword(ResetPasswordRequest dto) {
        if (dto.newPassword().getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new AppException(ErrorCode.AUTH_PASSWORD_TOO_LONG,
                    "Mật khẩu quá dài. Vui lòng chọn mật khẩu ngắn hơn (tối đa 72 bytes, ký tự tiếng Việt chiếm 2-3 bytes).",
                    HttpStatus.BAD_REQUEST);
        }
        ResetPasswordPayload payload = (ResetPasswordPayload) otpService.verify(OtpPurpose.RESET_PASSWORD,
                dto.tempToken(), dto.otpCode(), "Vui lòng gửi lại yêu cầu quên mật khẩu.");
        if (payload == null || payload.accountId() == null) {
            throw new AppException(ErrorCode.AUTH_OTP_SESSION_INVALID,
                    "Phiên OTP không hợp lệ hoặc không tồn tại", HttpStatus.BAD_REQUEST);
        }
        Account account = accountService.findById(payload.accountId())
                .orElseThrow(() -> new AppException(ErrorCode.AUTH_OTP_SESSION_INVALID,
                        "Phiên OTP không hợp lệ hoặc không tồn tại", HttpStatus.BAD_REQUEST));

        account.setPasswordHash(passwordEncoder.encode(dto.newPassword()));
        account.setUpdatedAt(LocalDateTime.now());
        accountService.save(account);
        refreshTokenRepository.deleteByAccountId(account.getId());
        otpService.consume(dto.tempToken());
    }

    @Override
    public OtpChallengeResponse changePassword(Long accountId, ChangePasswordRequest dto) {
        if (dto.newPassword().getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new AppException(ErrorCode.AUTH_PASSWORD_TOO_LONG,
                    "Mật khẩu quá dài. Vui lòng chọn mật khẩu ngắn hơn (tối đa 72 bytes, ký tự tiếng Việt chiếm 2-3 bytes).",
                    HttpStatus.BAD_REQUEST);
        }
        Account account = accountService.getActiveAccount(accountId);
        if (dto.currentPassword().getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES
                || !passwordEncoder.matches(dto.currentPassword(), account.getPasswordHash())) {
            throw new AppException(ErrorCode.AUTH_PASSWORD_INCORRECT,
                    "Mật khẩu hiện tại không đúng.", HttpStatus.BAD_REQUEST);
        }
        if (passwordEncoder.matches(dto.newPassword(), account.getPasswordHash())) {
            throw new AppException(ErrorCode.AUTH_PASSWORD_UNCHANGED,
                    "Mật khẩu mới không được trùng với mật khẩu hiện tại.", HttpStatus.BAD_REQUEST);
        }
        User user = userService.findByAccountId(accountId)
                .orElseThrow(() -> new AppException(ErrorCode.AUTH_UNAUTHORIZED,
                        "Phiên đăng nhập không còn hiệu lực. Vui lòng đăng nhập lại.", HttpStatus.UNAUTHORIZED));

        OtpSession session = otpService.issue(OtpPurpose.CHANGE_PASSWORD, user.getEmail(),
                new ChangePasswordPayload(account.getId(), passwordEncoder.encode(dto.newPassword())));
        emailService.sendOtpEmail(user.getEmail(), session.otpCode(), "Mã OTP Đổi Mật Khẩu");

        return new OtpChallengeResponse(session.tempToken());
    }

    @Override
    @Transactional
    public void verifyChangePasswordOtp(OtpVerifyRequest dto) {
        ChangePasswordPayload payload = (ChangePasswordPayload) otpService.verify(OtpPurpose.CHANGE_PASSWORD,
                dto.tempToken(), dto.otpCode(), "Vui lòng thực hiện lại thao tác đổi mật khẩu.");
        if (payload == null || payload.accountId() == null || payload.encodedPassword() == null) {
            throw new AppException(ErrorCode.AUTH_OTP_SESSION_INVALID,
                    "Phiên OTP không hợp lệ hoặc không tồn tại", HttpStatus.BAD_REQUEST);
        }
        Account account = accountService.findById(payload.accountId())
                .orElseThrow(() -> new AppException(ErrorCode.AUTH_OTP_SESSION_INVALID,
                        "Phiên OTP không hợp lệ hoặc không tồn tại", HttpStatus.BAD_REQUEST));

        account.setPasswordHash(payload.encodedPassword());
        account.setUpdatedAt(LocalDateTime.now());
        accountService.save(account);
        refreshTokenRepository.deleteByAccountId(account.getId());
        otpService.consume(dto.tempToken());
    }

    @Override
    public OtpChallengeResponse resendChangePasswordOtp(Long accountId) {
        User user = userService.findByAccountId(accountId)
                .orElseThrow(() -> new AppException(ErrorCode.AUTH_UNAUTHORIZED,
                        "Phiên đăng nhập không còn hiệu lực. Vui lòng đăng nhập lại.", HttpStatus.UNAUTHORIZED));
        OtpSession session = otpService.resendByTarget(OtpPurpose.CHANGE_PASSWORD, user.getEmail(),
                "Không tìm thấy phiên đổi mật khẩu cho tài khoản này. Vui lòng thực hiện lại thao tác đổi mật khẩu.");

        emailService.sendOtpEmailAsync(user.getEmail(), session.otpCode(), "Mã OTP Đổi Mật Khẩu (Gửi lại)");
        return new OtpChallengeResponse(session.tempToken());
    }

    @Override
    @Transactional
    public LoginResponse login(LoginRequest dto) {
        if (dto.password().getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new AppException(ErrorCode.AUTH_PASSWORD_TOO_LONG,
                    "Mật khẩu quá dài. Vui lòng chọn mật khẩu ngắn hơn (tối đa 72 bytes, ký tự tiếng Việt chiếm 2-3 bytes).",
                    HttpStatus.BAD_REQUEST);
        }
        String identifier = dto.identifier().trim();
        Account account = accountService.findByUsernameForUpdate(identifier)
                .orElseGet(() -> accountService.findAccountByUserEmailForUpdate(identifier).orElse(null));
        if (account == null) {
            passwordEncoder.matches(dto.password(), DUMMY_PASSWORD_HASH);
            throw invalidCredentials();
        }
        if (!passwordEncoder.matches(dto.password(), account.getPasswordHash())) {
            throw invalidCredentials();
        }
        if (AccountStatus.LOCKED.equals(account.getStatus())) {
            throw new AppException(ErrorCode.AUTH_ACCOUNT_LOCKED,
                    "Tài khoản đã bị khóa. Vui lòng liên hệ quản trị viên.", HttpStatus.FORBIDDEN);
        }
        LocalDateTime now = LocalDateTime.now();
        if (AccountStatus.PENDING_DELETION.equals(account.getStatus())) {
            LocalDateTime deletionScheduledAt = account.getDeletionScheduledAt();
            if (deletionScheduledAt == null || !deletionScheduledAt.isAfter(now)) {
                throw new AppException(ErrorCode.AUTH_ACCOUNT_INACTIVE,
                        "Tài khoản đã hết thời hạn khôi phục và đang chờ xoá vĩnh viễn. Vui lòng liên hệ quản trị viên nếu cần hỗ trợ.",
                        HttpStatus.FORBIDDEN);
            }
            account.setStatus(AccountStatus.ACTIVE);
            account.setDeletionRequestedAt(null);
            account.setDeletionScheduledAt(null);
            account.setUpdatedAt(now);
            accountService.save(account);
            refreshTokenRepository.deleteByAccountId(account.getId());
        } else if (!AccountStatus.ACTIVE.equals(account.getStatus())) {
            throw new AppException(ErrorCode.AUTH_ACCOUNT_INACTIVE,
                    "Tài khoản đã bị vô hiệu hóa. Vui lòng liên hệ quản trị viên.", HttpStatus.FORBIDDEN);
        }
        User user = userService.findByAccountId(account.getId()).orElse(null);
        if (user == null) {
            throw invalidCredentials();
        }
        String accessToken = jwtService.generateToken(account, user);

        refreshTokenRepository.deleteByExpiresAtBefore(LocalDateTime.now());
        String refreshToken = jwtService.generateRefreshToken();
        RefreshToken storedRefreshToken = new RefreshToken();
        storedRefreshToken.setAccount(account);
        storedRefreshToken.setTokenHash(jwtService.hashToken(refreshToken));
        storedRefreshToken.setExpiresAt(LocalDateTime.now().plusSeconds(jwtService.getRefreshExpirationSeconds()));
        refreshTokenRepository.save(storedRefreshToken);

        return new LoginResponse(accessToken, refreshToken, "Bearer", jwtService.getExpirationSeconds(),
                jwtService.getRefreshExpirationSeconds(), userMapper.toResponse(account, user));
    }

    @Override
    @Transactional(readOnly = true)
    public RefreshResponse refresh(RefreshTokenRequest dto) {
        RefreshToken stored = refreshTokenRepository.findByTokenHash(jwtService.hashToken(dto.refreshToken()))
                .orElseThrow(() -> new AppException(ErrorCode.AUTH_REFRESH_TOKEN_NOT_FOUND,
                        "Refresh token không hợp lệ hoặc không tồn tại. Vui lòng đăng nhập lại.",
                        HttpStatus.UNAUTHORIZED));
        if (stored.getRevokedAt() != null) {
            throw new AppException(ErrorCode.AUTH_REFRESH_TOKEN_REVOKED,
                    "Phiên đăng nhập đã kết thúc. Vui lòng đăng nhập lại.", HttpStatus.UNAUTHORIZED);
        }
        if (stored.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new AppException(ErrorCode.AUTH_REFRESH_TOKEN_EXPIRED,
                    "Refresh token đã hết hạn. Vui lòng đăng nhập lại.", HttpStatus.UNAUTHORIZED);
        }
        Account account = stored.getAccount();
        if (AccountStatus.LOCKED.equals(account.getStatus())) {
            throw new AppException(ErrorCode.AUTH_ACCOUNT_LOCKED,
                    "Tài khoản đã bị khóa. Vui lòng liên hệ quản trị viên.", HttpStatus.FORBIDDEN);
        }
        if (!AccountStatus.ACTIVE.equals(account.getStatus())) {
            throw new AppException(ErrorCode.AUTH_ACCOUNT_INACTIVE,
                    "Tài khoản đã bị vô hiệu hóa. Vui lòng liên hệ quản trị viên.", HttpStatus.FORBIDDEN);
        }
        User user = userService.findByAccountId(account.getId()).orElse(null);
        if (user == null) {
            throw new AppException(ErrorCode.AUTH_REFRESH_TOKEN_NOT_FOUND,
                    "Refresh token không hợp lệ hoặc không tồn tại. Vui lòng đăng nhập lại.",
                    HttpStatus.UNAUTHORIZED);
        }
        String accessToken = jwtService.generateToken(account, user);
        return new RefreshResponse(accessToken, "Bearer", jwtService.getExpirationSeconds());
    }

    @Override
    @Transactional
    public void logout(RefreshTokenRequest dto) {
        RefreshToken stored = refreshTokenRepository.findByTokenHash(jwtService.hashToken(dto.refreshToken()))
                .orElseThrow(() -> new AppException(ErrorCode.AUTH_REFRESH_TOKEN_NOT_FOUND,
                        "Refresh token không hợp lệ hoặc không tồn tại.", HttpStatus.UNAUTHORIZED));
        if (stored.getRevokedAt() == null) {
            stored.setRevokedAt(LocalDateTime.now());
            refreshTokenRepository.save(stored);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse me(Long accountId) {
        Account account = accountService.getActiveAccount(accountId);
        User user = userService.findByAccountId(accountId)
                .orElseThrow(() -> new AppException(ErrorCode.AUTH_UNAUTHORIZED,
                        "Phiên đăng nhập không còn hiệu lực. Vui lòng đăng nhập lại.", HttpStatus.UNAUTHORIZED));
        return userMapper.toResponse(account, user);
    }

    private AppException invalidCredentials() {
        return new AppException(ErrorCode.AUTH_INVALID_CREDENTIALS,
                "Username/email hoặc mật khẩu không đúng.", HttpStatus.UNAUTHORIZED);
    }

    private void ensureUnique(String username, String email, String phone) {
        if (accountService.existsByUsername(username)) {
            throw new AppException(ErrorCode.AUTH_USERNAME_EXISTS, "Username đã tồn tại", HttpStatus.CONFLICT);
        }
        if (userService.existsByEmail(email)) {
            throw new AppException(ErrorCode.AUTH_EMAIL_EXISTS, "Email đã tồn tại", HttpStatus.CONFLICT);
        }
        if (phone != null && userService.existsByPhone(phone)) {
            throw new AppException(ErrorCode.AUTH_PHONE_EXISTS, "Số điện thoại đã tồn tại", HttpStatus.CONFLICT);
        }
    }
}
