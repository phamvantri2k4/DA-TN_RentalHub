package rentalhub_be.services.impl;

import jakarta.persistence.criteria.Predicate;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import rentalhub_be.common.constant.AccountStatus;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.common.specification.FilterCriteria;
import rentalhub_be.common.specification.GenericSortBuilder;
import rentalhub_be.common.specification.GenericSpecification;
import rentalhub_be.common.specification.SearchRequest;
import rentalhub_be.dto.auth.OtpChallengeResponse;
import rentalhub_be.dto.auth.OtpVerifyRequest;
import rentalhub_be.dto.otp.AccountCreationPayload;
import rentalhub_be.dto.otp.ChangeEmailPayload;
import rentalhub_be.dto.otp.OtpPurpose;
import rentalhub_be.dto.otp.OtpSession;
import rentalhub_be.dto.users.CreateUserRequest;
import rentalhub_be.dto.users.ResetUserPasswordRequest;
import rentalhub_be.dto.users.UpdateUserRequest;
import rentalhub_be.dto.users.UpdateUserStatusRequest;
import rentalhub_be.dto.users.UserResponse;
import rentalhub_be.dto.users.UserUpdateProfileRequest;
import rentalhub_be.dto.users.UserUpdateProfileResponse;
import rentalhub_be.entities.Account;
import rentalhub_be.entities.User;
import rentalhub_be.mapper.UserMapper;
import rentalhub_be.repository.RefreshTokenRepository;
import rentalhub_be.repository.UserRepository;
import rentalhub_be.services.AccountService;
import rentalhub_be.services.AvatarStorageService;
import rentalhub_be.services.EmailService;
import rentalhub_be.services.OtpService;
import rentalhub_be.services.UserService;

@Service
public class UserServiceImpl implements UserService {

    private static final Logger logger = LoggerFactory.getLogger(UserServiceImpl.class);

    private static final String KEYWORD_FIELD = "keyword";
    private static final int DEFAULT_PAGE_SIZE = 10;
    private static final int MAX_PAGE_SIZE = 50;
    private static final Sort DEFAULT_SORT = Sort.by(Sort.Direction.DESC, "createdAt")
            .and(Sort.by(Sort.Direction.DESC, "id"));
    private static final int MAX_PASSWORD_BYTES = 72;
    private static final int DELETION_GRACE_DAYS = 30;

    private final UserRepository userRepository;
    private final AccountService accountService;
    private final UserMapper userMapper;
    private final OtpService otpService;
    private final EmailService emailService;
    private final AvatarStorageService avatarStorageService;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenRepository refreshTokenRepository;

    public UserServiceImpl(UserRepository userRepository, AccountService accountService, UserMapper userMapper,
            OtpService otpService, EmailService emailService, AvatarStorageService avatarStorageService,
            PasswordEncoder passwordEncoder, RefreshTokenRepository refreshTokenRepository) {
        this.userRepository = userRepository;
        this.accountService = accountService;
        this.userMapper = userMapper;
        this.otpService = otpService;
        this.emailService = emailService;
        this.avatarStorageService = avatarStorageService;
        this.passwordEncoder = passwordEncoder;
        this.refreshTokenRepository = refreshTokenRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse getMyProfile(Long accountId) {
        Account account = accountService.getActiveAccount(accountId);
        User user = userRepository.findByAccountId(accountId)
                .orElseThrow(this::sessionInvalid);
        return userMapper.toResponse(account, user);
    }

    @Override
    @Transactional
    public UserUpdateProfileResponse updateMyProfile(Long accountId, UserUpdateProfileRequest request) {
        Account account = accountService.getActiveAccount(accountId);
        User user = userRepository.findByAccountId(accountId)
                .orElseThrow(this::sessionInvalid);

        boolean profileChanged = false;

        if (request.fullName() != null) {
            String fullName = request.fullName().trim();
            if (fullName.isEmpty()) {
                throw new AppException(ErrorCode.VALIDATION_FAILED,
                        "Họ tên không được để trống", HttpStatus.BAD_REQUEST);
            }
            user.setFullName(fullName);
            profileChanged = true;
        }

        if (request.phone() != null) {
            String phone = normalizeOptional(request.phone());
            if (phone != null && userRepository.existsByPhoneAndIdNot(phone, user.getId())) {
                throw new AppException(ErrorCode.AUTH_PHONE_EXISTS,
                        "Số điện thoại đã được sử dụng bởi tài khoản khác", HttpStatus.CONFLICT);
            }
            user.setPhone(phone);
            profileChanged = true;
        }

        if (request.address() != null) {
            user.setAddress(normalizeOptional(request.address()));
            profileChanged = true;
        }

        UserUpdateProfileResponse.EmailChangeChallenge emailChange = null;
        if (request.email() != null && !request.email().isBlank()) {
            String newEmail = request.email().trim();
            if (!newEmail.equalsIgnoreCase(user.getEmail())) {
                if (userRepository.existsByEmailAndIdNot(newEmail, user.getId())) {
                    throw new AppException(ErrorCode.AUTH_EMAIL_EXISTS,
                            "Email đã được sử dụng bởi tài khoản khác", HttpStatus.CONFLICT);
                }
                OtpSession session = otpService.issue(OtpPurpose.EMAIL_CHANGE, newEmail,
                        new ChangeEmailPayload(accountId, newEmail));
                // Gửi nền để API trả kết quả ngay, không chờ bắt tay SMTP (~1-2 giây).
                emailService.sendOtpEmailAsync(newEmail, session.otpCode(), "Mã OTP Xác Thực Email Mới");
                emailChange = new UserUpdateProfileResponse.EmailChangeChallenge(session.tempToken(), newEmail);
            }
        }

        if (profileChanged) {
            user.setUpdatedAt(LocalDateTime.now());
            userRepository.save(user);
        }

        return new UserUpdateProfileResponse(userMapper.toResponse(account, user), emailChange);
    }

    @Override
    @Transactional
    public UserResponse updateMyAvatar(Long accountId, MultipartFile file) {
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

        return userMapper.toResponse(account, user);
    }

    @Override
    @Transactional
    public UserResponse removeMyAvatar(Long accountId) {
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

        return userMapper.toResponse(account, user);
    }

    @Override
    @Transactional
    public UserResponse verifyEmailChange(Long accountId, OtpVerifyRequest request) {
        ChangeEmailPayload payload = (ChangeEmailPayload) otpService.verify(OtpPurpose.EMAIL_CHANGE,
                request.tempToken(), request.otpCode(), "Vui lòng thực hiện lại thao tác đổi email.");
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
        user.setEmailVerifiedAt(LocalDateTime.now());
        user.setUpdatedAt(LocalDateTime.now());
        userRepository.save(user);
        otpService.consume(request.tempToken());

        return userMapper.toResponse(account, user);
    }

    @Override
    public OtpChallengeResponse resendEmailChangeOtp(Long accountId, String email) {
        accountService.getActiveAccount(accountId);

        String target = email.trim();

        OtpSession session = otpService.resendByTarget(OtpPurpose.EMAIL_CHANGE, target,
                "Không tìm thấy phiên đổi email cho địa chỉ này. Vui lòng thực hiện lại thao tác đổi email.");

        emailService.sendOtpEmailAsync(target, session.otpCode(), "Mã OTP Xác Thực Email Mới (Gửi lại)");
        return new OtpChallengeResponse(session.tempToken());
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<UserResponse> searchUsers(SearchRequest request, Pageable pageable) {
        int safePage = Math.max(pageable.getPageNumber(), 0);
        int safeSize = pageable.getPageSize() < 1 ? DEFAULT_PAGE_SIZE
                : Math.min(pageable.getPageSize(), MAX_PAGE_SIZE);
        Pageable basePageable = PageRequest.of(safePage, safeSize, DEFAULT_SORT);

        List<FilterCriteria> filters = request.getFilters();
        List<FilterCriteria> genericFilters = filters == null ? null : filters.stream()
                .filter(filter -> !KEYWORD_FIELD.equals(filter.getField()))
                .toList();

        Specification<User> spec = new GenericSpecification<User>(genericFilters).and(keywordSpecification(filters));
        Pageable sortedPageable = GenericSortBuilder.applySorts(request.getSorts(), basePageable);
        Page<User> users = userRepository.findAll(spec, sortedPageable);

        return PageResponse.of(users.map(user -> userMapper.toResponse(user.getAccount(), user)));
    }

    private Specification<User> keywordSpecification(List<FilterCriteria> filters) {
        return (root, query, builder) -> {
            if (filters == null) {
                return builder.conjunction();
            }
            List<Predicate> predicates = new ArrayList<>();
            for (FilterCriteria filter : filters) {
                if (!KEYWORD_FIELD.equals(filter.getField()) || filter.getValue() == null) {
                    continue;
                }
                String keyword = String.valueOf(filter.getValue()).trim().toLowerCase(Locale.ROOT);
                if (keyword.isEmpty()) {
                    continue;
                }
                String pattern = "%" + keyword + "%";
                predicates.add(builder.like(builder.lower(root.join("account").get("username")), pattern));
                predicates.add(builder.like(builder.lower(root.get("email")), pattern));
                predicates.add(builder.like(builder.lower(root.get("fullName")), pattern));
                predicates.add(builder.like(root.get("phone"), pattern));
            }
            return predicates.isEmpty() ? builder.conjunction() : builder.or(predicates.toArray(new Predicate[0]));
        };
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

    @Override
    public OtpChallengeResponse createUser(CreateUserRequest request) {
        if (request.password().getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new AppException(
                    ErrorCode.AUTH_PASSWORD_TOO_LONG,
                    "Mật khẩu quá dài. Vui lòng chọn mật khẩu ngắn hơn (tối đa 72 bytes, ký tự tiếng Việt chiếm 2-3 bytes).",
                    HttpStatus.BAD_REQUEST);
        }

        if (accountService.existsByUsername(request.username())) {
            throw new AppException(
                    ErrorCode.AUTH_USERNAME_EXISTS,
                    "Username đã tồn tại",
                    HttpStatus.CONFLICT);
        }

        if (userRepository.existsByEmail(request.email())) {
            throw new AppException(
                    ErrorCode.AUTH_EMAIL_EXISTS,
                    "Email đã tồn tại",
                    HttpStatus.CONFLICT);
        }

        String phone = normalizeOptional(request.phone());
        if (phone != null && userRepository.existsByPhone(phone)) {
            throw new AppException(
                    ErrorCode.AUTH_PHONE_EXISTS,
                    "Số điện thoại đã tồn tại",
                    HttpStatus.CONFLICT);
        }

        String role = request.role() == null || request.role().isBlank() ? "RENTER" : request.role().trim();

        OtpSession session = otpService.issue(OtpPurpose.USER_CREATION, request.email(),
                new AccountCreationPayload(request.username(), request.fullName(), request.email(), phone, role,
                        passwordEncoder.encode(request.password())));
        emailService.sendOtpEmail(request.email(), session.otpCode(), "Mã OTP Xác Nhận Tạo Tài Khoản");

        return new OtpChallengeResponse(session.tempToken());
    }

    @Override
    @Transactional
    public UserResponse verifyUserCreation(OtpVerifyRequest request) {
        AccountCreationPayload payload = (AccountCreationPayload) otpService.verify(OtpPurpose.USER_CREATION,
                request.tempToken(), request.otpCode(), "Vui lòng thực hiện lại thao tác tạo tài khoản.");

        if (payload == null || payload.encodedPassword() == null) {
            throw new AppException(
                    ErrorCode.AUTH_OTP_SESSION_INVALID,
                    "Phiên OTP không hợp lệ hoặc không tồn tại",
                    HttpStatus.BAD_REQUEST);
        }

        if (accountService.existsByUsername(payload.username())) {
            throw new AppException(
                    ErrorCode.AUTH_USERNAME_EXISTS,
                    "Username đã tồn tại",
                    HttpStatus.CONFLICT);
        }

        if (userRepository.existsByEmail(payload.email())) {
            throw new AppException(
                    ErrorCode.AUTH_EMAIL_EXISTS,
                    "Email đã tồn tại",
                    HttpStatus.CONFLICT);
        }

        if (payload.phone() != null && userRepository.existsByPhone(payload.phone())) {
            throw new AppException(
                    ErrorCode.AUTH_PHONE_EXISTS,
                    "Số điện thoại đã tồn tại",
                    HttpStatus.CONFLICT);
        }

        Account account = userMapper.toAccount(payload);
        Account savedAccount = accountService.save(account);
        User user = userMapper.toUser(payload, savedAccount);
        user.setEmailVerifiedAt(LocalDateTime.now());
        userRepository.save(user);
        otpService.consume(request.tempToken());

        return userMapper.toResponse(savedAccount, user);
    }

    @Override
    public OtpChallengeResponse resendUserCreationOtp(String email) {
        String target = email.trim();

        OtpSession session = otpService.resendByTarget(OtpPurpose.USER_CREATION, target,
                "Không tìm thấy phiên tạo tài khoản cho email này. Vui lòng thực hiện lại thao tác tạo tài khoản.");

        emailService.sendOtpEmailAsync(target, session.otpCode(), "Mã OTP Xác Nhận Tạo Tài Khoản (Gửi lại)");
        return new OtpChallengeResponse(session.tempToken());
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse getUserDetail(Long accountId) {
        User user = userRepository.findByAccountId(accountId)
                .orElseThrow(this::userNotFound);
        return userMapper.toResponse(user.getAccount(), user);
    }

    @Override
    @Transactional
    public UserResponse updateUser(Long accountId, UpdateUserRequest request) {
        User user = userRepository.findByAccountId(accountId)
                .orElseThrow(this::userNotFound);
        Account account = user.getAccount();

        if ("ADMIN".equalsIgnoreCase(account.getRole())) {
            throw new AppException(ErrorCode.AUTH_FORBIDDEN,
                    "Không thể cập nhật thông tin của quản trị viên", HttpStatus.FORBIDDEN);
        }

        if (AccountStatus.PENDING_DELETION.equals(account.getStatus())
                && !request.role().equals(account.getRole())) {
            throw new AppException(ErrorCode.AUTH_FORBIDDEN,
                    "Tài khoản đang chờ xoá; không thể thay đổi vai trò. Người dùng cần đăng nhập lại để khôi phục.",
                    HttpStatus.FORBIDDEN);
        }

        String phone = normalizeOptional(request.phone());
        if (phone != null && !phone.equals(user.getPhone())
                && userRepository.existsByPhoneAndIdNot(phone, user.getId())) {
            throw new AppException(ErrorCode.AUTH_PHONE_EXISTS,
                    "Số điện thoại đã được sử dụng bởi tài khoản khác", HttpStatus.CONFLICT);
        }

        user.setFullName(request.fullName());
        user.setPhone(phone);
        user.setAddress(normalizeOptional(request.address()));
        user.setUpdatedAt(LocalDateTime.now());

        if (!request.role().equals(account.getRole())) {
            account.setRole(request.role());
            account.setUpdatedAt(LocalDateTime.now());
            accountService.save(account);
        }

        userRepository.save(user);
        return userMapper.toResponse(account, user);
    }

    @Override
    @Transactional
    public UserResponse updateUserStatus(Long accountId, UpdateUserStatusRequest request) {
        User user = userRepository.findByAccountId(accountId)
                .orElseThrow(this::userNotFound);
        Account account = user.getAccount();

        if ("ADMIN".equalsIgnoreCase(account.getRole())) {
            throw new AppException(ErrorCode.AUTH_FORBIDDEN,
                    "Không thể thay đổi trạng thái của quản trị viên", HttpStatus.FORBIDDEN);
        }

        if (AccountStatus.PENDING_DELETION.equals(account.getStatus())) {
            throw new AppException(ErrorCode.AUTH_FORBIDDEN,
                    "Tài khoản đang chờ xoá. Người dùng cần đăng nhập lại để khôi phục.", HttpStatus.FORBIDDEN);
        }

        String status = request.status();
        if (!AccountStatus.ACTIVE.equals(status) && !AccountStatus.INACTIVE.equals(status)) {
            throw new AppException(ErrorCode.VALIDATION_FAILED,
                    "Trạng thái chỉ nhận giá trị ACTIVE hoặc INACTIVE", HttpStatus.BAD_REQUEST);
        }

        if (!status.equals(account.getStatus())) {
            account.setStatus(status);
            account.setUpdatedAt(LocalDateTime.now());
            accountService.save(account);
        }

        return userMapper.toResponse(account, user);
    }

    @Override
    @Transactional
    public UserResponse resetUserPassword(Long accountId, ResetUserPasswordRequest request) {
        User user = userRepository.findByAccountId(accountId)
                .orElseThrow(this::userNotFound);
        Account account = user.getAccount();

        if ("ADMIN".equalsIgnoreCase(account.getRole())) {
            throw new AppException(ErrorCode.AUTH_FORBIDDEN,
                    "Không thể đặt lại mật khẩu của quản trị viên", HttpStatus.FORBIDDEN);
        }

        if (request.newPassword().getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new AppException(ErrorCode.AUTH_PASSWORD_TOO_LONG,
                    "Mật khẩu quá dài. Vui lòng chọn mật khẩu ngắn hơn (tối đa 72 bytes, ký tự tiếng Việt chiếm 2-3 bytes).",
                    HttpStatus.BAD_REQUEST);
        }

        if (passwordEncoder.matches(request.newPassword(), account.getPasswordHash())) {
            throw new AppException(ErrorCode.AUTH_PASSWORD_UNCHANGED,
                    "Mật khẩu mới không được trùng với mật khẩu hiện tại.", HttpStatus.BAD_REQUEST);
        }

        account.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        account.setUpdatedAt(LocalDateTime.now());
        accountService.save(account);
        refreshTokenRepository.deleteByAccountId(account.getId());

        return userMapper.toResponse(account, user);
    }

    @Override
    @Transactional
    public void requestMyAccountDeletion(Long accountId) {
        Account account = accountService.findByIdForUpdate(accountId)
                .orElseThrow(this::userNotFound);

        if ("ADMIN".equalsIgnoreCase(account.getRole())) {
            throw new AppException(ErrorCode.AUTH_FORBIDDEN,
                    "Không thể xoá tài khoản quản trị viên", HttpStatus.FORBIDDEN);
        }

        if (AccountStatus.PENDING_DELETION.equals(account.getStatus())) {
            refreshTokenRepository.deleteByAccountId(accountId);
            return;
        }

        if (AccountStatus.LOCKED.equals(account.getStatus())) {
            throw new AppException(ErrorCode.AUTH_ACCOUNT_LOCKED,
                    "Tài khoản đã bị khóa. Vui lòng liên hệ quản trị viên.", HttpStatus.FORBIDDEN);
        }
        if (!AccountStatus.ACTIVE.equals(account.getStatus())) {
            throw new AppException(ErrorCode.AUTH_ACCOUNT_INACTIVE,
                    "Tài khoản đã bị vô hiệu hóa. Vui lòng liên hệ quản trị viên.", HttpStatus.FORBIDDEN);
        }

        userRepository.findByAccountId(accountId).orElseThrow(this::sessionInvalid);

        LocalDateTime now = LocalDateTime.now();
        account.setStatus(AccountStatus.PENDING_DELETION);
        account.setDeletionRequestedAt(now);
        account.setDeletionScheduledAt(now.plusDays(DELETION_GRACE_DAYS));
        account.setUpdatedAt(now);
        accountService.save(account);
        refreshTokenRepository.deleteByAccountId(accountId);
    }

    @Override
    @Transactional
    public boolean purgeExpiredAccount(Long accountId, LocalDateTime now) {
        Account account = accountService.findByIdForUpdate(accountId).orElse(null);
        if (account == null
                || !AccountStatus.PENDING_DELETION.equals(account.getStatus())
                || account.getDeletionScheduledAt() == null
                || account.getDeletionScheduledAt().isAfter(now)) {
            return false;
        }

        User user = userRepository.findByAccountId(accountId).orElse(null);
        if (user == null) {
            logger.warn("[AccountDeletion] Tài khoản {} đang chờ xoá nhưng không có hồ sơ người dùng; xoá tài khoản.",
                    account.getId());
            refreshTokenRepository.deleteByAccountId(accountId);
            accountService.delete(account);
            return true;
        }

        if ("ADMIN".equalsIgnoreCase(account.getRole())) {
            logger.warn("[AccountDeletion] Bỏ qua tài khoản ADMIN {} đang ở trạng thái chờ xoá.", account.getUsername());
            return false;
        }

        hardDeleteAccount(account, user,
                "Không thể xoá tài khoản đã hết thời hạn chờ vì còn dữ liệu liên quan.");
        return true;
    }

    @Override
    @Transactional
    public void deleteUser(Long accountId) {
        User user = userRepository.findByAccountId(accountId)
                .orElseThrow(this::userNotFound);
        Account account = user.getAccount();

        if ("ADMIN".equalsIgnoreCase(account.getRole())) {
            throw new AppException(ErrorCode.AUTH_FORBIDDEN,
                    "Không thể xoá tài khoản quản trị viên", HttpStatus.FORBIDDEN);
        }

        hardDeleteAccount(account, user,
                "Không thể xoá người dùng vì tài khoản còn dữ liệu liên quan. Hãy vô hiệu hoá tài khoản thay vì xoá.");
    }

    private void hardDeleteAccount(Account account, User user, String conflictMessage) {
        String avatarDeleteUrl = user.getAvatarDeleteUrl();
        boolean avatarShared = isAvatarShared(user.getAvatarUrl(), user.getId());

        try {
            refreshTokenRepository.deleteByAccountId(account.getId());
            userRepository.delete(user);
            userRepository.flush();
            accountService.delete(account);
        } catch (DataIntegrityViolationException exception) {
            logger.warn("[User] Không thể xoá tài khoản {} vì còn dữ liệu liên quan", account.getUsername());
            throw new AppException(ErrorCode.USER_DELETE_CONFLICT, conflictMessage, HttpStatus.CONFLICT);
        }

        if (avatarDeleteUrl != null && !avatarShared) {
            avatarStorageService.deleteAvatar(avatarDeleteUrl);
        }
    }

    private AppException userNotFound() {
        return new AppException(
                ErrorCode.USER_NOT_FOUND,
                "Không tìm thấy người dùng",
                HttpStatus.NOT_FOUND);
    }
}
