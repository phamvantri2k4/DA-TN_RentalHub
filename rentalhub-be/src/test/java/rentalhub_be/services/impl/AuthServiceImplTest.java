package rentalhub_be.services.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import rentalhub_be.common.constant.AccountStatus;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.config.JwtService;
import rentalhub_be.dto.auth.LoginRequest;
import rentalhub_be.dto.auth.LoginResponse;
import rentalhub_be.dto.auth.RegisterRequest;
import rentalhub_be.dto.users.UserResponse;
import rentalhub_be.entities.Account;
import rentalhub_be.entities.RefreshToken;
import rentalhub_be.entities.User;
import rentalhub_be.mapper.UserMapper;
import rentalhub_be.repository.RefreshTokenRepository;
import rentalhub_be.services.AccountService;
import rentalhub_be.services.EmailService;
import rentalhub_be.services.OtpService;
import rentalhub_be.services.UserService;

class AuthServiceImplTest {

    private static final Long ACCOUNT_ID = 1L;
    private static final Long USER_ID = 10L;
    private static final String IDENTIFIER = "minhanh";
    private static final String PASSWORD = "password123";
    private static final String PASSWORD_HASH = "password-hash";
    private static final String NEW_USERNAME = "newuser";
    private static final String NEW_EMAIL = "newuser@example.com";
    private static final String NEW_PHONE = "0987654321";

    private PasswordEncoder passwordEncoder;
    private AccountService accountService;
    private UserService userService;
    private UserMapper userMapper;
    private JwtService jwtService;
    private RefreshTokenRepository refreshTokenRepository;
    private AuthServiceImpl authService;

    @BeforeEach
    void setUp() {
        passwordEncoder = mock(PasswordEncoder.class);
        accountService = mock(AccountService.class);
        userService = mock(UserService.class);
        userMapper = mock(UserMapper.class);
        jwtService = mock(JwtService.class);
        refreshTokenRepository = mock(RefreshTokenRepository.class);
        authService = new AuthServiceImpl(
                passwordEncoder,
                accountService,
                userService,
                mock(EmailService.class),
                userMapper,
                mock(OtpService.class),
                jwtService,
                refreshTokenRepository);
    }

    @Test
    void login_restoresPendingAccountWithinGracePeriodAndIssuesNewSession() {
        Account account = account(AccountStatus.PENDING_DELETION);
        LocalDateTime requestedAt = LocalDateTime.now().minusDays(5);
        account.setDeletionRequestedAt(requestedAt);
        account.setDeletionScheduledAt(requestedAt.plusDays(30));
        User user = user(account);
        UserResponse response = response("ACTIVE");

        when(accountService.findByUsernameForUpdate(IDENTIFIER)).thenReturn(Optional.of(account));
        when(passwordEncoder.matches(PASSWORD, PASSWORD_HASH)).thenReturn(true);
        when(userService.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(user));
        when(jwtService.generateToken(account, user)).thenReturn("access-token");
        when(jwtService.generateRefreshToken()).thenReturn("refresh-token");
        when(jwtService.hashToken("refresh-token")).thenReturn(new byte[32]);
        when(jwtService.getExpirationSeconds()).thenReturn(900L);
        when(jwtService.getRefreshExpirationSeconds()).thenReturn(604800L);
        when(userMapper.toResponse(account, user)).thenReturn(response);

        LoginResponse result = authService.login(new LoginRequest(IDENTIFIER, PASSWORD));

        assertEquals("access-token", result.accessToken());
        assertEquals("refresh-token", result.refreshToken());
        assertEquals("Bearer", result.tokenType());
        assertEquals(900L, result.expiresIn());
        assertEquals(604800L, result.refreshExpiresIn());
        assertEquals(response, result.user());
        assertEquals("ACTIVE", account.getStatus());
        assertNull(account.getDeletionRequestedAt());
        assertNull(account.getDeletionScheduledAt());
        assertNotNull(account.getUpdatedAt());
        verify(accountService).save(account);
        verify(refreshTokenRepository).deleteByAccountId(ACCOUNT_ID);
        verify(refreshTokenRepository).save(any(RefreshToken.class));
    }

    @Test
    void login_rejectsPendingAccountAfterGracePeriodWithoutRestoring() {
        Account account = account(AccountStatus.PENDING_DELETION);
        account.setDeletionRequestedAt(LocalDateTime.now().minusDays(31));
        account.setDeletionScheduledAt(LocalDateTime.now().minusDays(1));

        when(accountService.findByUsernameForUpdate(IDENTIFIER)).thenReturn(Optional.of(account));
        when(passwordEncoder.matches(PASSWORD, PASSWORD_HASH)).thenReturn(true);

        AppException ex = assertThrows(AppException.class,
                () -> authService.login(new LoginRequest(IDENTIFIER, PASSWORD)));

        assertEquals(ErrorCode.AUTH_ACCOUNT_INACTIVE, ex.getErrorCode());
        assertEquals(HttpStatus.FORBIDDEN, ex.getHttpStatus());
        assertEquals("PENDING_DELETION", account.getStatus());
        assertNotNull(account.getDeletionScheduledAt());
        verify(accountService, never()).save(any());
        verify(refreshTokenRepository, never()).deleteByAccountId(any());
        verify(jwtService, never()).generateToken(any(Account.class), any(User.class));
    }

    @Test
    void login_doesNotRestorePendingAccountWithWrongPassword() {
        Account account = account(AccountStatus.PENDING_DELETION);
        account.setDeletionRequestedAt(LocalDateTime.now().minusDays(5));
        account.setDeletionScheduledAt(LocalDateTime.now().plusDays(25));

        when(accountService.findByUsernameForUpdate(IDENTIFIER)).thenReturn(Optional.of(account));
        when(passwordEncoder.matches(PASSWORD, PASSWORD_HASH)).thenReturn(false);

        AppException ex = assertThrows(AppException.class,
                () -> authService.login(new LoginRequest(IDENTIFIER, PASSWORD)));

        assertEquals(ErrorCode.AUTH_PASSWORD_INCORRECT, ex.getErrorCode());
        assertEquals(HttpStatus.UNAUTHORIZED, ex.getHttpStatus());
        assertEquals("PENDING_DELETION", account.getStatus());
        assertNotNull(account.getDeletionScheduledAt());
        verify(accountService, never()).save(any());
    }

    @Test
    void login_reportsAccountNotFoundWhenIdentifierDoesNotExist() {
        when(accountService.findByUsernameForUpdate(IDENTIFIER)).thenReturn(Optional.empty());
        when(accountService.findAccountByUserEmailForUpdate(IDENTIFIER)).thenReturn(Optional.empty());

        AppException ex = assertThrows(AppException.class,
                () -> authService.login(new LoginRequest(IDENTIFIER, PASSWORD)));

        assertEquals(ErrorCode.AUTH_ACCOUNT_NOT_FOUND, ex.getErrorCode());
        assertEquals(HttpStatus.NOT_FOUND, ex.getHttpStatus());
        verify(userService, never()).findByAccountId(any());
        verify(jwtService, never()).generateToken(any(Account.class), any(User.class));
    }

    @Test
    void register_reportsDuplicateUsername() {
        when(accountService.existsByUsername(NEW_USERNAME)).thenReturn(true);

        AppException ex = assertThrows(AppException.class, () -> authService.register(registerRequest()));

        assertEquals(ErrorCode.AUTH_USERNAME_EXISTS, ex.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, ex.getHttpStatus());
    }

    @Test
    void register_reportsDuplicateEmail() {
        when(userService.existsByEmail(NEW_EMAIL)).thenReturn(true);

        AppException ex = assertThrows(AppException.class, () -> authService.register(registerRequest()));

        assertEquals(ErrorCode.AUTH_EMAIL_EXISTS, ex.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, ex.getHttpStatus());
    }

    @Test
    void register_reportsDuplicatePhone() {
        when(userService.existsByPhone(NEW_PHONE)).thenReturn(true);

        AppException ex = assertThrows(AppException.class, () -> authService.register(registerRequest()));

        assertEquals(ErrorCode.AUTH_PHONE_EXISTS, ex.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, ex.getHttpStatus());
    }

    @Test
    void login_supportsEmailIdentifierForActiveAccount() {
        Account account = account(AccountStatus.ACTIVE);
        User user = user(account);
        UserResponse response = response("ACTIVE");

        when(accountService.findByUsernameForUpdate("an@example.com")).thenReturn(Optional.empty());
        when(accountService.findAccountByUserEmailForUpdate("an@example.com")).thenReturn(Optional.of(account));
        when(passwordEncoder.matches(PASSWORD, PASSWORD_HASH)).thenReturn(true);
        when(userService.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(user));
        when(jwtService.generateToken(account, user)).thenReturn("access-token");
        when(jwtService.generateRefreshToken()).thenReturn("refresh-token");
        when(jwtService.hashToken("refresh-token")).thenReturn(new byte[32]);
        when(jwtService.getExpirationSeconds()).thenReturn(900L);
        when(jwtService.getRefreshExpirationSeconds()).thenReturn(604800L);
        when(userMapper.toResponse(account, user)).thenReturn(response);

        LoginResponse result = authService.login(new LoginRequest("an@example.com", PASSWORD));

        assertEquals("access-token", result.accessToken());
        assertEquals("ACTIVE", account.getStatus());
        assertNull(account.getDeletionRequestedAt());
        verify(accountService, never()).save(any());
        verify(accountService).findAccountByUserEmailForUpdate("an@example.com");
    }

    private RegisterRequest registerRequest() {
        return new RegisterRequest(NEW_USERNAME, PASSWORD, "Nguyễn Văn Mới", NEW_EMAIL, NEW_PHONE, "RENTER");
    }

    private Account account(String status) {
        Account account = new Account();
        account.setId(ACCOUNT_ID);
        account.setUsername(IDENTIFIER);
        account.setPasswordHash(PASSWORD_HASH);
        account.setRole("RENTER");
        account.setStatus(status);
        return account;
    }

    private User user(Account account) {
        User user = new User();
        user.setId(USER_ID);
        user.setAccount(account);
        user.setFullName("Nguyễn Văn An");
        user.setEmail("an@example.com");
        return user;
    }

    private UserResponse response(String status) {
        return new UserResponse(ACCOUNT_ID, USER_ID, IDENTIFIER, "RENTER", status, "Nguyễn Văn An",
                "an@example.com", "0912345678", "Hà Nội", null, LocalDateTime.now(), LocalDateTime.now(), null);
    }
}
