package rentalhub_be.services.impl;

import java.time.LocalDateTime;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.dto.auth.OtpChallengeResponse;
import rentalhub_be.dto.auth.OtpVerifyRequest;
import rentalhub_be.dto.otp.ChangeEmailPayload;
import rentalhub_be.dto.otp.OtpPurpose;
import rentalhub_be.dto.otp.OtpSession;
import rentalhub_be.dto.user.EmailChangeChallenge;
import rentalhub_be.dto.user.PatchProfileRequest;
import rentalhub_be.dto.user.UpdateProfileResponse;
import rentalhub_be.dto.user.UserProfileDetail;
import rentalhub_be.entities.Account;
import rentalhub_be.entities.User;
import rentalhub_be.mapper.UserMapper;
import rentalhub_be.repository.UserRepository;
import rentalhub_be.services.AccountService;
import rentalhub_be.services.AvatarStorageService;
import rentalhub_be.services.EmailService;
import rentalhub_be.services.OtpService;
import rentalhub_be.services.UserService;

@Service
public class UserServiceImpl implements UserService {

    private static final Logger logger = LoggerFactory.getLogger(UserServiceImpl.class);

    private final UserRepository userRepository;
    private final AccountService accountService;
    private final UserMapper userMapper;
    private final OtpService otpService;
    private final EmailService emailService;
    private final AvatarStorageService avatarStorageService;

    public UserServiceImpl(UserRepository userRepository, AccountService accountService, UserMapper userMapper,
            OtpService otpService, EmailService emailService, AvatarStorageService avatarStorageService) {
        this.userRepository = userRepository;
        this.accountService = accountService;
        this.userMapper = userMapper;
        this.otpService = otpService;
        this.emailService = emailService;
        this.avatarStorageService = avatarStorageService;
    }

    @Override
    @Transactional(readOnly = true)
    public UserProfileDetail getMyProfile(Long accountId) {
        Account account = accountService.getActiveAccount(accountId);
        User user = userRepository.findByAccountId(accountId)
                .orElseThrow(this::sessionInvalid);
        return userMapper.toProfileDetail(account, user);
    }

    @Override
    @Transactional
    public UpdateProfileResponse updateMyProfile(Long accountId, PatchProfileRequest request) {
        Account account = accountService.getActiveAccount(accountId);
        User user = userRepository.findByAccountId(accountId)
                .orElseThrow(this::sessionInvalid);

        boolean profileChanged = false;

        if (request.getFullName() != null) {
            String fullName = request.getFullName().trim();
            if (fullName.isEmpty()) {
                throw new AppException(ErrorCode.VALIDATION_FAILED,
                        "Họ tên không được để trống", HttpStatus.BAD_REQUEST);
            }
            user.setFullName(fullName);
            profileChanged = true;
        }

        if (request.getPhone() != null) {
            String phone = normalizeOptional(request.getPhone());
            if (phone != null && userRepository.existsByPhoneAndIdNot(phone, user.getId())) {
                throw new AppException(ErrorCode.AUTH_PHONE_EXISTS,
                        "Số điện thoại đã được sử dụng bởi tài khoản khác", HttpStatus.CONFLICT);
            }
            user.setPhone(phone);
            profileChanged = true;
        }

        if (request.getAddress() != null) {
            user.setAddress(normalizeOptional(request.getAddress()));
            profileChanged = true;
        }

        EmailChangeChallenge emailChange = null;
        if (request.getEmail() != null && !request.getEmail().isBlank()) {
            String newEmail = request.getEmail().trim();
            if (!newEmail.equalsIgnoreCase(user.getEmail())) {
                if (userRepository.existsByEmailAndIdNot(newEmail, user.getId())) {
                    throw new AppException(ErrorCode.AUTH_EMAIL_EXISTS,
                            "Email đã được sử dụng bởi tài khoản khác", HttpStatus.CONFLICT);
                }
                OtpSession session = otpService.issue(OtpPurpose.EMAIL_CHANGE, newEmail,
                        new ChangeEmailPayload(accountId, newEmail));
                // Gửi nền để API trả kết quả ngay, không chờ bắt tay SMTP (~1-2 giây).
                emailService.sendOtpEmailAsync(newEmail, session.otpCode(), "Mã OTP Xác Thực Email Mới");
                emailChange = new EmailChangeChallenge(session.tempToken(), newEmail);
            }
        }

        if (profileChanged) {
            user.setUpdatedAt(LocalDateTime.now());
            userRepository.save(user);
        }

        return new UpdateProfileResponse(userMapper.toProfileDetail(account, user), emailChange);
    }

    @Override
    @Transactional
    public UserProfileDetail updateMyAvatar(Long accountId, MultipartFile file) {
        Account account = accountService.getActiveAccount(accountId);
        User user = userRepository.findByAccountId(accountId)
                .orElseThrow(this::sessionInvalid);

        String previousAvatarUrl = user.getAvatarUrl();
        String previousDeleteUrl = user.getAvatarDeleteUrl();
        AvatarStorageService.AvatarUploadResult uploaded = avatarStorageService.uploadAvatar(user.getId(), file);

        user.setAvatarUrl(uploaded.url());
        user.setAvatarDeleteUrl(uploaded.deleteUrl());
        user.setUpdatedAt(LocalDateTime.now());
        userRepository.save(user);

        if (previousDeleteUrl != null && !previousDeleteUrl.equals(uploaded.deleteUrl())
                && !isAvatarShared(previousAvatarUrl, user.getId())) {
            avatarStorageService.deleteAvatar(previousDeleteUrl);
        }

        return userMapper.toProfileDetail(account, user);
    }

    @Override
    @Transactional
    public UserProfileDetail removeMyAvatar(Long accountId) {
        Account account = accountService.getActiveAccount(accountId);
        User user = userRepository.findByAccountId(accountId)
                .orElseThrow(this::sessionInvalid);

        String avatarUrl = user.getAvatarUrl();
        String deleteUrl = user.getAvatarDeleteUrl();
        if (avatarUrl != null || deleteUrl != null) {
            user.setAvatarUrl(null);
            user.setAvatarDeleteUrl(null);
            user.setUpdatedAt(LocalDateTime.now());
            userRepository.save(user);
        }

        if (deleteUrl != null && !isAvatarShared(avatarUrl, user.getId())) {
            avatarStorageService.deleteAvatar(deleteUrl);
        }

        return userMapper.toProfileDetail(account, user);
    }

    @Override
    @Transactional
    public UserProfileDetail verifyEmailChange(Long accountId, OtpVerifyRequest request) {
        ChangeEmailPayload payload = (ChangeEmailPayload) otpService.verify(OtpPurpose.EMAIL_CHANGE,
                request.getTempToken(), request.getOtpCode(), "Vui lòng thực hiện lại thao tác đổi email.");
        if (payload == null || payload.newEmail() == null || !accountId.equals(payload.accountId())) {
            throw new AppException(ErrorCode.AUTH_OTP_SESSION_INVALID,
                    "Phiên OTP không hợp lệ hoặc không tồn tại", HttpStatus.BAD_REQUEST);
        }

        Account account = accountService.getActiveAccount(accountId);
        User user = userRepository.findByAccountId(accountId)
                .orElseThrow(this::sessionInvalid);

        String newEmail = payload.newEmail().trim();
        if (userRepository.existsByEmailAndIdNot(newEmail, user.getId())) {
            throw new AppException(ErrorCode.AUTH_EMAIL_EXISTS,
                    "Email đã được sử dụng bởi tài khoản khác", HttpStatus.CONFLICT);
        }

        user.setEmail(newEmail);
        user.setUpdatedAt(LocalDateTime.now());
        userRepository.save(user);
        otpService.consume(request.getTempToken());

        return userMapper.toProfileDetail(account, user);
    }

    @Override
    public OtpChallengeResponse resendEmailChangeOtp(Long accountId, String email) {
        accountService.getActiveAccount(accountId);

        String target = email.trim();
        OtpSession session = otpService.findFirst(OtpPurpose.EMAIL_CHANGE, target)
                .orElseThrow(() -> new AppException(ErrorCode.AUTH_OTP_SESSION_NOT_FOUND,
                        "Không tìm thấy phiên đổi email cho địa chỉ này. Vui lòng thực hiện lại thao tác đổi email.",
                        HttpStatus.NOT_FOUND));
        String otpCode = otpService.resend(OtpPurpose.EMAIL_CHANGE, session.tempToken());

        // Giữ gửi đồng bộ để báo lỗi ngay nếu email không nhận được thư khi người dùng bấm "Gửi lại".
        emailService.sendOtpEmail(target, otpCode, "Mã OTP Xác Thực Email Mới (Gửi lại)");
        return new OtpChallengeResponse(session.tempToken());
    }

    @Override
    public Optional<User> findByEmail(String email) {
        return userRepository.findByEmail(email);
    }

    @Override
    public Optional<User> findByAccountId(Long accountId) {
        return userRepository.findByAccountId(accountId);
    }

    @Override
    public boolean existsByEmail(String email) {
        return userRepository.existsByEmail(email);
    }

    @Override
    public boolean existsByPhone(String phone) {
        return userRepository.existsByPhone(phone);
    }

    @Override
    @Transactional
    public User save(User user) {
        return userRepository.save(user);
    }

    private String normalizeOptional(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private boolean isAvatarShared(String avatarUrl, Long userId) {
        if (avatarUrl == null) {
            return false;
        }
        boolean shared = userRepository.existsByAvatarUrlAndIdNot(avatarUrl, userId);
        if (shared) {
            logger.info("[Avatar] Ảnh {} vẫn còn tài khoản khác sử dụng — không xoá khỏi ImgBB", avatarUrl);
        }
        return shared;
    }

    private AppException sessionInvalid() {
        return new AppException(ErrorCode.AUTH_UNAUTHORIZED,
                "Phiên đăng nhập không còn hiệu lực. Vui lòng đăng nhập lại.", HttpStatus.UNAUTHORIZED);
    }
}
