package rentalhub_be.services.impl;

import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.dto.auth.OtpChallengeResponse;
import rentalhub_be.dto.auth.OtpVerifyRequest;
import rentalhub_be.dto.auth.RegisterRequest;
import rentalhub_be.dto.otp.OtpPurpose;
import rentalhub_be.dto.otp.OtpSession;
import rentalhub_be.dto.otp.RegisterPayload;
import rentalhub_be.entities.Account;
import rentalhub_be.entities.User;
import rentalhub_be.mapper.AuthMapper;
import rentalhub_be.repository.AccountRepository;
import rentalhub_be.repository.UserRepository;
import rentalhub_be.services.AuthService;
import rentalhub_be.services.EmailService;
import rentalhub_be.services.OtpService;

@Service
public class AuthServiceImpl implements AuthService {

    private static final int MAX_PASSWORD_BYTES = 72;

    private final PasswordEncoder passwordEncoder;
    private final AccountRepository accountRepository;
    private final UserRepository userRepository;
    private final EmailService emailService;
    private final AuthMapper authMapper;
    private final OtpService otpService;

    public AuthServiceImpl(PasswordEncoder passwordEncoder, AccountRepository accountRepository,
            UserRepository userRepository, EmailService emailService, AuthMapper authMapper,
            OtpService otpService) {
        this.passwordEncoder = passwordEncoder;
        this.accountRepository = accountRepository;
        this.userRepository = userRepository;
        this.emailService = emailService;
        this.authMapper = authMapper;
        this.otpService = otpService;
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
