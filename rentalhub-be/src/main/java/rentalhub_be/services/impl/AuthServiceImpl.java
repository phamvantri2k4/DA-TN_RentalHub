package rentalhub_be.services.impl;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.config.JwtService;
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
import rentalhub_be.dto.otp.OtpPurpose;
import rentalhub_be.dto.otp.OtpSession;
import rentalhub_be.dto.otp.RegisterPayload;
import rentalhub_be.dto.otp.ResetPasswordPayload;
import rentalhub_be.entities.Account;
import rentalhub_be.entities.RefreshToken;
import rentalhub_be.entities.User;
import rentalhub_be.mapper.AuthMapper;
import rentalhub_be.repository.AccountRepository;
import rentalhub_be.repository.RefreshTokenRepository;
import rentalhub_be.repository.UserRepository;
import rentalhub_be.services.AuthService;
import rentalhub_be.services.EmailService;
import rentalhub_be.services.OtpService;

@Service
public class AuthServiceImpl implements AuthService {

    private static final int MAX_PASSWORD_BYTES = 72;
    private static final String DUMMY_PASSWORD_HASH = "$2a$10$604iDUoB0zNjFw63h6xMZOl33o7Nk7CUek/dHOVZw9TksvPZlx9Mq";

    private final PasswordEncoder passwordEncoder;
    private final AccountRepository accountRepository;
    private final UserRepository userRepository;
    private final EmailService emailService;
    private final AuthMapper authMapper;
    private final OtpService otpService;
    private final JwtService jwtService;
    private final RefreshTokenRepository refreshTokenRepository;

    public AuthServiceImpl(PasswordEncoder passwordEncoder, AccountRepository accountRepository,
            UserRepository userRepository, EmailService emailService, AuthMapper authMapper,
            OtpService otpService, JwtService jwtService, RefreshTokenRepository refreshTokenRepository) {
        this.passwordEncoder = passwordEncoder;
        this.accountRepository = accountRepository;
        this.userRepository = userRepository;
        this.emailService = emailService;
        this.authMapper = authMapper;
        this.otpService = otpService;
        this.jwtService = jwtService;
        this.refreshTokenRepository = refreshTokenRepository;
    }

    @Override
    public OtpChallengeResponse register(RegisterRequest dto) {
        if (dto.getPassword().getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new AppException(ErrorCode.AUTH_PASSWORD_TOO_LONG,
                    "Mật khẩu quá dài. Vui lòng chọn mật khẩu ngắn hơn (tối đa 72 bytes, ký tự tiếng Việt chiếm 2-3 bytes).",
                    HttpStatus.BAD_REQUEST);
        }
        String phone = dto.getPhone() == null || dto.getPhone().isBlank() ? null : dto.getPhone().trim();
        String role = dto.getRole() == null || dto.getRole().isBlank() ? "RENTER" : dto.getRole().trim();
        ensureUnique(dto.getUsername(), dto.getEmail(), phone);

        OtpSession session = otpService.issue(OtpPurpose.REGISTER, dto.getEmail(),
                new RegisterPayload(dto.getUsername(), dto.getFullName(), dto.getEmail(), phone, role,
                        passwordEncoder.encode(dto.getPassword())));
        emailService.sendOtpEmail(dto.getEmail(), session.otpCode(), "Mã OTP Xác Nhận Đăng Ký");

        return new OtpChallengeResponse(session.tempToken());
    }

    @Override
    @Transactional
    public void verifyRegistrationOtp(OtpVerifyRequest dto) {
        RegisterPayload payload = (RegisterPayload) otpService.verify(OtpPurpose.REGISTER, dto.getTempToken(),
                dto.getOtpCode(), "Vui lòng đăng ký lại.");
        ensureUnique(payload.username(), payload.email(), payload.phone());

        Account account = authMapper.toAccount(payload);
        Account savedAccount = accountRepository.save(account);
        User user = authMapper.toUser(payload, savedAccount);
        userRepository.save(user);

        otpService.consume(dto.getTempToken());
    }

    @Override
    public OtpChallengeResponse resendRegistrationOtp(String email) {
        OtpSession session = otpService.findFirst(OtpPurpose.REGISTER, email)
                .orElseThrow(() -> new AppException(ErrorCode.AUTH_OTP_SESSION_NOT_FOUND,
                        "Không tìm thấy phiên đăng ký cho email này. Vui lòng đăng ký lại.", HttpStatus.NOT_FOUND));
        String otpCode = otpService.resend(OtpPurpose.REGISTER, session.tempToken());

        emailService.sendOtpEmail(email, otpCode, "Mã OTP Xác Nhận Đăng Ký (Gửi lại)");
        return new OtpChallengeResponse(session.tempToken());
    }

    @Override
    public OtpChallengeResponse forgotPassword(ForgotPasswordRequest dto) {
        String email = dto.getEmail().trim();
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new AppException(ErrorCode.AUTH_EMAIL_NOT_FOUND,
                        "Email chưa được đăng ký trong hệ thống.", HttpStatus.NOT_FOUND));

        OtpSession session = otpService.issue(OtpPurpose.RESET_PASSWORD, user.getEmail(),
                new ResetPasswordPayload(user.getAccount().getId()));
        emailService.sendOtpEmail(user.getEmail(), session.otpCode(), "Mã OTP Đặt Lại Mật Khẩu");

        return new OtpChallengeResponse(session.tempToken());
    }

    @Override
    public void verifyPasswordResetOtp(OtpVerifyRequest dto) {
        otpService.verify(OtpPurpose.RESET_PASSWORD, dto.getTempToken(), dto.getOtpCode(),
                "Vui lòng gửi lại yêu cầu quên mật khẩu.");
    }

    @Override
    public OtpChallengeResponse resendPasswordResetOtp(String email) {
        OtpSession session = otpService.findFirst(OtpPurpose.RESET_PASSWORD, email.trim())
                .orElseThrow(() -> new AppException(ErrorCode.AUTH_OTP_SESSION_NOT_FOUND,
                        "Không tìm thấy phiên đặt lại mật khẩu cho email này. Vui lòng gửi lại yêu cầu quên mật khẩu.",
                        HttpStatus.NOT_FOUND));
        String otpCode = otpService.resend(OtpPurpose.RESET_PASSWORD, session.tempToken());

        emailService.sendOtpEmail(email.trim(), otpCode, "Mã OTP Đặt Lại Mật Khẩu (Gửi lại)");
        return new OtpChallengeResponse(session.tempToken());
    }

    @Override
    @Transactional
    public void resetPassword(ResetPasswordRequest dto) {
        if (dto.getNewPassword().getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new AppException(ErrorCode.AUTH_PASSWORD_TOO_LONG,
                    "Mật khẩu quá dài. Vui lòng chọn mật khẩu ngắn hơn (tối đa 72 bytes, ký tự tiếng Việt chiếm 2-3 bytes).",
                    HttpStatus.BAD_REQUEST);
        }
        ResetPasswordPayload payload = (ResetPasswordPayload) otpService.verify(OtpPurpose.RESET_PASSWORD,
                dto.getTempToken(), dto.getOtpCode(), "Vui lòng gửi lại yêu cầu quên mật khẩu.");
        if (payload == null || payload.accountId() == null) {
            throw new AppException(ErrorCode.AUTH_OTP_SESSION_INVALID,
                    "Phiên OTP không hợp lệ hoặc không tồn tại", HttpStatus.BAD_REQUEST);
        }
        Account account = accountRepository.findById(payload.accountId())
                .orElseThrow(() -> new AppException(ErrorCode.AUTH_OTP_SESSION_INVALID,
                        "Phiên OTP không hợp lệ hoặc không tồn tại", HttpStatus.BAD_REQUEST));

        account.setPasswordHash(passwordEncoder.encode(dto.getNewPassword()));
        account.setUpdatedAt(LocalDateTime.now());
        accountRepository.save(account);
        refreshTokenRepository.deleteByAccountId(account.getId());
        otpService.consume(dto.getTempToken());
    }

    @Override
    @Transactional
    public LoginResponse login(LoginRequest dto) {
        if (dto.getPassword().getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new AppException(ErrorCode.AUTH_PASSWORD_TOO_LONG,
                    "Mật khẩu quá dài. Vui lòng chọn mật khẩu ngắn hơn (tối đa 72 bytes, ký tự tiếng Việt chiếm 2-3 bytes).",
                    HttpStatus.BAD_REQUEST);
        }
        String identifier = dto.getIdentifier().trim();
        Account account = accountRepository.findByUsername(identifier)
                .orElseGet(() -> userRepository.findByEmail(identifier).map(User::getAccount).orElse(null));
        if (account == null) {
            passwordEncoder.matches(dto.getPassword(), DUMMY_PASSWORD_HASH);
            throw invalidCredentials();
        }
        if (!passwordEncoder.matches(dto.getPassword(), account.getPasswordHash())) {
            throw invalidCredentials();
        }
        if ("LOCKED".equals(account.getStatus())) {
            throw new AppException(ErrorCode.AUTH_ACCOUNT_LOCKED,
                    "Tài khoản đã bị khóa. Vui lòng liên hệ quản trị viên.", HttpStatus.FORBIDDEN);
        }
        if (!"ACTIVE".equals(account.getStatus())) {
            throw new AppException(ErrorCode.AUTH_ACCOUNT_INACTIVE,
                    "Tài khoản đã bị vô hiệu hóa. Vui lòng liên hệ quản trị viên.", HttpStatus.FORBIDDEN);
        }
        User user = userRepository.findByAccountId(account.getId()).orElse(null);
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
                jwtService.getRefreshExpirationSeconds(), toProfile(account, user));
    }

    @Override
    @Transactional(readOnly = true)
    public RefreshResponse refresh(RefreshTokenRequest dto) {
        RefreshToken stored = refreshTokenRepository.findByTokenHash(jwtService.hashToken(dto.getRefreshToken()))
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
        if ("LOCKED".equals(account.getStatus())) {
            throw new AppException(ErrorCode.AUTH_ACCOUNT_LOCKED,
                    "Tài khoản đã bị khóa. Vui lòng liên hệ quản trị viên.", HttpStatus.FORBIDDEN);
        }
        if (!"ACTIVE".equals(account.getStatus())) {
            throw new AppException(ErrorCode.AUTH_ACCOUNT_INACTIVE,
                    "Tài khoản đã bị vô hiệu hóa. Vui lòng liên hệ quản trị viên.", HttpStatus.FORBIDDEN);
        }
        User user = userRepository.findByAccountId(account.getId()).orElse(null);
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
        RefreshToken stored = refreshTokenRepository.findByTokenHash(jwtService.hashToken(dto.getRefreshToken()))
                .orElseThrow(() -> new AppException(ErrorCode.AUTH_REFRESH_TOKEN_NOT_FOUND,
                        "Refresh token không hợp lệ hoặc không tồn tại.", HttpStatus.UNAUTHORIZED));
        if (stored.getRevokedAt() == null) {
            stored.setRevokedAt(LocalDateTime.now());
            refreshTokenRepository.save(stored);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public UserProfile me(Long accountId) {
        Account account = accountRepository.findById(accountId)
                .filter(found -> "ACTIVE".equals(found.getStatus()))
                .orElseThrow(() -> new AppException(ErrorCode.AUTH_UNAUTHORIZED,
                        "Phiên đăng nhập không còn hiệu lực. Vui lòng đăng nhập lại.", HttpStatus.UNAUTHORIZED));
        User user = userRepository.findByAccountId(accountId)
                .orElseThrow(() -> new AppException(ErrorCode.AUTH_UNAUTHORIZED,
                        "Phiên đăng nhập không còn hiệu lực. Vui lòng đăng nhập lại.", HttpStatus.UNAUTHORIZED));
        return toProfile(account, user);
    }

    private AppException invalidCredentials() {
        return new AppException(ErrorCode.AUTH_INVALID_CREDENTIALS,
                "Username/email hoặc mật khẩu không đúng.", HttpStatus.UNAUTHORIZED);
    }

    private UserProfile toProfile(Account account, User user) {
        return new UserProfile(account.getId(), user.getId(), account.getUsername(), user.getEmail(),
                user.getFullName(), account.getRole(), user.getAvatarUrl());
    }

    private void ensureUnique(String username, String email, String phone) {
        if (accountRepository.existsByUsername(username)) {
            throw new AppException(ErrorCode.AUTH_USERNAME_EXISTS, "Username đã tồn tại", HttpStatus.CONFLICT);
        }
        if (userRepository.existsByEmail(email)) {
            throw new AppException(ErrorCode.AUTH_EMAIL_EXISTS, "Email đã tồn tại", HttpStatus.CONFLICT);
        }
        if (phone != null && userRepository.existsByPhone(phone)) {
            throw new AppException(ErrorCode.AUTH_PHONE_EXISTS, "Số điện thoại đã tồn tại", HttpStatus.CONFLICT);
        }
    }
}
