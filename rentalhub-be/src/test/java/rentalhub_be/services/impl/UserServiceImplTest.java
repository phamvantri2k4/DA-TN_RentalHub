package rentalhub_be.services.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.dto.users.ResetUserPasswordRequest;
import rentalhub_be.dto.users.UpdateUserRequest;
import rentalhub_be.dto.users.UpdateUserStatusRequest;
import rentalhub_be.dto.users.UserResponse;
import rentalhub_be.entities.Account;
import rentalhub_be.entities.User;
import rentalhub_be.mapper.UserMapper;
import rentalhub_be.repository.RefreshTokenRepository;
import rentalhub_be.repository.UserRepository;
import rentalhub_be.services.AccountService;
import rentalhub_be.services.AvatarStorageService;
import rentalhub_be.services.EmailService;
import rentalhub_be.services.OtpService;

class UserServiceImplTest {

    private static final Long ACCOUNT_ID = 1L;
    private static final Long USER_ID = 10L;

    private UserRepository userRepository;
    private AccountService accountService;
    private UserMapper userMapper;
    private PasswordEncoder passwordEncoder;
    private RefreshTokenRepository refreshTokenRepository;
    private AvatarStorageService avatarStorageService;
    private UserServiceImpl userService;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        accountService = mock(AccountService.class);
        userMapper = mock(UserMapper.class);
        passwordEncoder = mock(PasswordEncoder.class);
        refreshTokenRepository = mock(RefreshTokenRepository.class);
        avatarStorageService = mock(AvatarStorageService.class);
        userService = new UserServiceImpl(
                userRepository,
                accountService,
                userMapper,
                mock(OtpService.class),
                mock(EmailService.class),
                avatarStorageService,
                passwordEncoder,
                refreshTokenRepository);
    }

    @Test
    void updateUser_updatesFieldsAndRole_whenPhoneUnchanged() {
        Account account = account("RENTER");
        User user = user(account);
        when(userRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(user));

        UserResponse expected = response("OWNER", "ACTIVE", "Nguyễn Văn Bình", "0912345678", "Hà Nội");
        when(userMapper.toResponse(account, user)).thenReturn(expected);

        UserResponse result = userService.updateUser(ACCOUNT_ID,
                new UpdateUserRequest("  Nguyễn  Văn  Bình ", " 0912345678 ", " Hà Nội ", "OWNER"));

        assertEquals(expected, result);
        assertEquals("Nguyễn Văn Bình", user.getFullName());
        assertEquals("0912345678", user.getPhone());
        assertEquals("Hà Nội", user.getAddress());
        assertEquals("OWNER", account.getRole());
        assertNotNull(user.getUpdatedAt());
        assertNotNull(account.getUpdatedAt());
        verify(userRepository, never()).existsByPhoneAndIdNot(any(), any());
        verify(userRepository).save(user);
        verify(accountService).save(account);
    }

    @Test
    void updateUser_clearsPhoneAndAddress_whenBlank() {
        Account account = account("RENTER");
        User user = user(account);
        when(userRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(user));

        userService.updateUser(ACCOUNT_ID, new UpdateUserRequest("Nguyễn Văn An", "  ", "", "RENTER"));

        assertNull(user.getPhone());
        assertNull(user.getAddress());
        verify(accountService, never()).save(any());
        verify(userRepository).save(user);
    }

    @Test
    void updateUser_rejectsAdminTarget() {
        Account account = account("ADMIN");
        User user = user(account);
        when(userRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(user));

        AppException ex = assertThrows(AppException.class, () -> userService.updateUser(ACCOUNT_ID,
                new UpdateUserRequest("Nguyễn Văn An", "", "", "RENTER")));

        assertEquals(ErrorCode.AUTH_FORBIDDEN, ex.getErrorCode());
        assertEquals(HttpStatus.FORBIDDEN, ex.getHttpStatus());
        verify(userRepository, never()).save(any());
    }

    @Test
    void updateUser_rejectsPhoneUsedByAnotherAccount() {
        Account account = account("RENTER");
        User user = user(account);
        when(userRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(user));
        when(userRepository.existsByPhoneAndIdNot("0987654321", USER_ID)).thenReturn(true);

        AppException ex = assertThrows(AppException.class, () -> userService.updateUser(ACCOUNT_ID,
                new UpdateUserRequest("Nguyễn Văn An", "0987654321", "", "RENTER")));

        assertEquals(ErrorCode.AUTH_PHONE_EXISTS, ex.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, ex.getHttpStatus());
        verify(userRepository, never()).save(any());
    }

    @Test
    void updateUser_throwsNotFound_whenAccountMissing() {
        when(userRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.empty());

        AppException ex = assertThrows(AppException.class, () -> userService.updateUser(ACCOUNT_ID,
                new UpdateUserRequest("Nguyễn Văn An", "", "", "RENTER")));

        assertEquals(ErrorCode.USER_NOT_FOUND, ex.getErrorCode());
        assertEquals(HttpStatus.NOT_FOUND, ex.getHttpStatus());
    }

    @Test
    void updateUserStatus_activatesInactiveUser() {
        Account account = account("RENTER");
        account.setStatus("INACTIVE");
        User user = user(account);
        when(userRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(user));

        UserResponse expected = response("RENTER", "ACTIVE", "Nguyễn Văn An", "0912345678", "Hà Nội");
        when(userMapper.toResponse(account, user)).thenReturn(expected);

        UserResponse result = userService.updateUserStatus(ACCOUNT_ID, new UpdateUserStatusRequest("active"));

        assertEquals(expected, result);
        assertEquals("ACTIVE", account.getStatus());
        assertNotNull(account.getUpdatedAt());
        verify(accountService).save(account);
    }

    @Test
    void updateUserStatus_deactivatesActiveUser() {
        Account account = account("RENTER");
        User user = user(account);
        when(userRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(user));

        UserResponse expected = response("RENTER", "INACTIVE", "Nguyễn Văn An", "0912345678", "Hà Nội");
        when(userMapper.toResponse(account, user)).thenReturn(expected);

        UserResponse result = userService.updateUserStatus(ACCOUNT_ID, new UpdateUserStatusRequest("INACTIVE"));

        assertEquals(expected, result);
        assertEquals("INACTIVE", account.getStatus());
        assertNotNull(account.getUpdatedAt());
        verify(accountService).save(account);
    }

    @Test
    void updateUserStatus_skipsSave_whenStatusUnchanged() {
        Account account = account("RENTER");
        User user = user(account);
        when(userRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(user));

        UserResponse expected = response("RENTER", "ACTIVE", "Nguyễn Văn An", "0912345678", "Hà Nội");
        when(userMapper.toResponse(account, user)).thenReturn(expected);

        UserResponse result = userService.updateUserStatus(ACCOUNT_ID, new UpdateUserStatusRequest("ACTIVE"));

        assertEquals(expected, result);
        assertNull(account.getUpdatedAt());
        verify(accountService, never()).save(any());
    }

    @Test
    void updateUserStatus_rejectsAdminTarget() {
        Account account = account("ADMIN");
        User user = user(account);
        when(userRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(user));

        AppException ex = assertThrows(AppException.class,
                () -> userService.updateUserStatus(ACCOUNT_ID, new UpdateUserStatusRequest("INACTIVE")));

        assertEquals(ErrorCode.AUTH_FORBIDDEN, ex.getErrorCode());
        assertEquals(HttpStatus.FORBIDDEN, ex.getHttpStatus());
        verify(accountService, never()).save(any());
    }

    @Test
    void updateUserStatus_rejectsUnsupportedStatus() {
        Account account = account("RENTER");
        User user = user(account);
        when(userRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(user));

        AppException ex = assertThrows(AppException.class,
                () -> userService.updateUserStatus(ACCOUNT_ID, new UpdateUserStatusRequest("LOCKED")));

        assertEquals(ErrorCode.VALIDATION_FAILED, ex.getErrorCode());
        assertEquals(HttpStatus.BAD_REQUEST, ex.getHttpStatus());
        assertEquals("ACTIVE", account.getStatus());
        verify(accountService, never()).save(any());
    }

    @Test
    void updateUserStatus_throwsNotFound_whenAccountMissing() {
        when(userRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.empty());

        AppException ex = assertThrows(AppException.class,
                () -> userService.updateUserStatus(ACCOUNT_ID, new UpdateUserStatusRequest("INACTIVE")));

        assertEquals(ErrorCode.USER_NOT_FOUND, ex.getErrorCode());
        assertEquals(HttpStatus.NOT_FOUND, ex.getHttpStatus());
    }

    @Test
    void updateUserStatus_rejectsPendingDeletionAccount() {
        Account account = account("RENTER");
        account.setStatus("PENDING_DELETION");
        User user = user(account);
        when(userRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(user));

        AppException ex = assertThrows(AppException.class,
                () -> userService.updateUserStatus(ACCOUNT_ID, new UpdateUserStatusRequest("INACTIVE")));

        assertEquals(ErrorCode.AUTH_FORBIDDEN, ex.getErrorCode());
        assertEquals(HttpStatus.FORBIDDEN, ex.getHttpStatus());
        verify(accountService, never()).save(any());
    }

    @Test
    void updateUser_rejectsRoleChangeForPendingDeletionAccount() {
        Account account = account("RENTER");
        account.setStatus("PENDING_DELETION");
        User user = user(account);
        when(userRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(user));

        AppException ex = assertThrows(AppException.class, () -> userService.updateUser(ACCOUNT_ID,
                new UpdateUserRequest("Nguyễn Văn An", "0912345678", "Hà Nội", "OWNER")));

        assertEquals(ErrorCode.AUTH_FORBIDDEN, ex.getErrorCode());
        assertEquals(HttpStatus.FORBIDDEN, ex.getHttpStatus());
        verify(accountService, never()).save(any());
        verify(userRepository, never()).save(any());
    }

    @Test
    void resetUserPassword_hashesPasswordAndRevokesSessions() {
        Account account = account("RENTER");
        User user = user(account);
        when(userRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("new-pass-123", "old-hash")).thenReturn(false);
        when(passwordEncoder.encode("new-pass-123")).thenReturn("encoded-new-pass");

        UserResponse expected = response("RENTER", "ACTIVE", "Nguyễn Văn An", "0912345678", "Hà Nội");
        when(userMapper.toResponse(account, user)).thenReturn(expected);

        UserResponse result = userService.resetUserPassword(ACCOUNT_ID,
                new ResetUserPasswordRequest("new-pass-123"));

        assertEquals(expected, result);
        assertEquals("encoded-new-pass", account.getPasswordHash());
        assertNotNull(account.getUpdatedAt());
        verify(passwordEncoder).encode("new-pass-123");
        verify(accountService).save(account);
        verify(refreshTokenRepository).deleteByAccountId(ACCOUNT_ID);
    }

    @Test
    void resetUserPassword_rejectsAdminTarget() {
        Account account = account("ADMIN");
        User user = user(account);
        when(userRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(user));

        AppException ex = assertThrows(AppException.class, () -> userService.resetUserPassword(ACCOUNT_ID,
                new ResetUserPasswordRequest("new-pass-123")));

        assertEquals(ErrorCode.AUTH_FORBIDDEN, ex.getErrorCode());
        assertEquals(HttpStatus.FORBIDDEN, ex.getHttpStatus());
        verify(passwordEncoder, never()).encode(any());
        verify(accountService, never()).save(any());
        verify(refreshTokenRepository, never()).deleteByAccountId(any());
    }

    @Test
    void resetUserPassword_rejectsSamePassword() {
        Account account = account("RENTER");
        User user = user(account);
        when(userRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("old-hash", "old-hash")).thenReturn(true);

        AppException ex = assertThrows(AppException.class, () -> userService.resetUserPassword(ACCOUNT_ID,
                new ResetUserPasswordRequest("old-hash")));

        assertEquals(ErrorCode.AUTH_PASSWORD_UNCHANGED, ex.getErrorCode());
        assertEquals(HttpStatus.BAD_REQUEST, ex.getHttpStatus());
        verify(passwordEncoder, never()).encode(any());
        verify(accountService, never()).save(any());
        verify(refreshTokenRepository, never()).deleteByAccountId(any());
    }

    @Test
    void resetUserPassword_rejectsPasswordOverByteLimit() {
        Account account = account("RENTER");
        User user = user(account);
        when(userRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(user));

        AppException ex = assertThrows(AppException.class, () -> userService.resetUserPassword(ACCOUNT_ID,
                new ResetUserPasswordRequest("a".repeat(73))));

        assertEquals(ErrorCode.AUTH_PASSWORD_TOO_LONG, ex.getErrorCode());
        assertEquals(HttpStatus.BAD_REQUEST, ex.getHttpStatus());
        verify(passwordEncoder, never()).encode(any());
        verify(accountService, never()).save(any());
        verify(refreshTokenRepository, never()).deleteByAccountId(any());
    }

    @Test
    void resetUserPassword_throwsNotFound_whenAccountMissing() {
        when(userRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.empty());

        AppException ex = assertThrows(AppException.class, () -> userService.resetUserPassword(ACCOUNT_ID,
                new ResetUserPasswordRequest("new-pass-123")));

        assertEquals(ErrorCode.USER_NOT_FOUND, ex.getErrorCode());
        assertEquals(HttpStatus.NOT_FOUND, ex.getHttpStatus());
    }

    @Test
    void deleteUser_removesUserAccountAndRevokesSessions() {
        Account account = account("RENTER");
        User user = user(account);
        when(userRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(user));

        userService.deleteUser(ACCOUNT_ID);

        verify(refreshTokenRepository).deleteByAccountId(ACCOUNT_ID);
        verify(userRepository).delete(user);
        verify(userRepository).flush();
        verify(accountService).delete(account);
        verify(avatarStorageService, never()).deleteAvatar(any());
    }

    @Test
    void deleteUser_deletesStoredAvatar_whenNotShared() {
        Account account = account("RENTER");
        User user = user(account);
        user.setAvatarUrl("https://img.example/avatar.jpg");
        user.setAvatarDeleteUrl("https://img.example/delete/avatar");
        when(userRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(user));
        when(userRepository.existsByAvatarUrlAndIdNot("https://img.example/avatar.jpg", USER_ID)).thenReturn(false);

        userService.deleteUser(ACCOUNT_ID);

        verify(avatarStorageService).deleteAvatar("https://img.example/delete/avatar");
    }

    @Test
    void requestMyAccountDeletion_schedulesDeletionAndRevokesSessions() {
        Account account = account("RENTER");
        User user = user(account);
        when(accountService.findByIdForUpdate(ACCOUNT_ID)).thenReturn(Optional.of(account));
        when(userRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(user));

        LocalDateTime before = LocalDateTime.now();
        userService.requestMyAccountDeletion(ACCOUNT_ID);
        LocalDateTime after = LocalDateTime.now();

        assertEquals("PENDING_DELETION", account.getStatus());
        assertNotNull(account.getDeletionRequestedAt());
        assertNotNull(account.getDeletionScheduledAt());
        assertFalse(account.getDeletionRequestedAt().isBefore(before));
        assertFalse(account.getDeletionRequestedAt().isAfter(after));
        assertEquals(account.getDeletionRequestedAt().plusDays(30), account.getDeletionScheduledAt());
        assertNotNull(account.getUpdatedAt());
        verify(accountService).save(account);
        verify(refreshTokenRepository).deleteByAccountId(ACCOUNT_ID);
        verify(userRepository, never()).delete(any(User.class));
        verify(accountService, never()).delete(account);
    }

    @Test
    void requestMyAccountDeletion_isIdempotentWhenAlreadyPending() {
        Account account = account("RENTER");
        LocalDateTime requestedAt = LocalDateTime.now().minusDays(5);
        account.setStatus("PENDING_DELETION");
        account.setDeletionRequestedAt(requestedAt);
        account.setDeletionScheduledAt(requestedAt.plusDays(30));
        when(accountService.findByIdForUpdate(ACCOUNT_ID)).thenReturn(Optional.of(account));

        userService.requestMyAccountDeletion(ACCOUNT_ID);

        assertEquals(requestedAt, account.getDeletionRequestedAt());
        assertEquals(requestedAt.plusDays(30), account.getDeletionScheduledAt());
        verify(accountService, never()).save(any());
        verify(refreshTokenRepository).deleteByAccountId(ACCOUNT_ID);
        verify(userRepository, never()).delete(any(User.class));
        verify(accountService, never()).delete(account);
    }

    @Test
    void requestMyAccountDeletion_rejectsAdminTarget() {
        Account account = account("ADMIN");
        when(accountService.findByIdForUpdate(ACCOUNT_ID)).thenReturn(Optional.of(account));

        AppException ex = assertThrows(AppException.class, () -> userService.requestMyAccountDeletion(ACCOUNT_ID));

        assertEquals(ErrorCode.AUTH_FORBIDDEN, ex.getErrorCode());
        assertEquals(HttpStatus.FORBIDDEN, ex.getHttpStatus());
        verify(accountService, never()).save(any());
        verify(refreshTokenRepository, never()).deleteByAccountId(any());
    }

    @Test
    void purgeExpiredAccount_deletesExpiredPendingAccount() {
        Account account = account("RENTER");
        account.setStatus("PENDING_DELETION");
        account.setDeletionScheduledAt(LocalDateTime.now().minusSeconds(1));
        User user = user(account);
        when(accountService.findByIdForUpdate(ACCOUNT_ID)).thenReturn(Optional.of(account));
        when(userRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(user));

        boolean deleted = userService.purgeExpiredAccount(ACCOUNT_ID, LocalDateTime.now());

        assertTrue(deleted);
        verify(refreshTokenRepository).deleteByAccountId(ACCOUNT_ID);
        verify(userRepository).delete(user);
        verify(userRepository).flush();
        verify(accountService).delete(account);
        verify(avatarStorageService, never()).deleteAvatar(any());
    }

    @Test
    void purgeExpiredAccount_skipsAccountRestoredBeforePurge() {
        Account account = account("RENTER");
        when(accountService.findByIdForUpdate(ACCOUNT_ID)).thenReturn(Optional.of(account));

        boolean deleted = userService.purgeExpiredAccount(ACCOUNT_ID, LocalDateTime.now());

        assertFalse(deleted);
        verify(refreshTokenRepository, never()).deleteByAccountId(any());
        verify(userRepository, never()).delete(any(User.class));
        verify(accountService, never()).delete(account);
    }

    @Test
    void purgeExpiredAccount_skipsAccountBeforeScheduledTime() {
        Account account = account("RENTER");
        account.setStatus("PENDING_DELETION");
        account.setDeletionScheduledAt(LocalDateTime.now().plusDays(1));
        when(accountService.findByIdForUpdate(ACCOUNT_ID)).thenReturn(Optional.of(account));

        boolean deleted = userService.purgeExpiredAccount(ACCOUNT_ID, LocalDateTime.now());

        assertFalse(deleted);
        verify(refreshTokenRepository, never()).deleteByAccountId(any());
        verify(accountService, never()).delete(account);
    }

    @Test
    void purgeExpiredAccount_skipsAdminAccount() {
        Account account = account("ADMIN");
        account.setStatus("PENDING_DELETION");
        account.setDeletionScheduledAt(LocalDateTime.now().minusSeconds(1));
        User user = user(account);
        when(accountService.findByIdForUpdate(ACCOUNT_ID)).thenReturn(Optional.of(account));
        when(userRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(user));

        boolean deleted = userService.purgeExpiredAccount(ACCOUNT_ID, LocalDateTime.now());

        assertFalse(deleted);
        verify(refreshTokenRepository, never()).deleteByAccountId(any());
        verify(userRepository, never()).delete(user);
        verify(accountService, never()).delete(account);
    }

    @Test
    void purgeExpiredAccount_mapsRelatedDataConflict() {
        Account account = account("RENTER");
        account.setStatus("PENDING_DELETION");
        account.setDeletionScheduledAt(LocalDateTime.now().minusSeconds(1));
        User user = user(account);
        when(accountService.findByIdForUpdate(ACCOUNT_ID)).thenReturn(Optional.of(account));
        when(userRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(user));
        doThrow(new DataIntegrityViolationException("foreign key")).when(userRepository).flush();

        AppException ex = assertThrows(AppException.class,
                () -> userService.purgeExpiredAccount(ACCOUNT_ID, LocalDateTime.now()));

        assertEquals(ErrorCode.USER_DELETE_CONFLICT, ex.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, ex.getHttpStatus());
        verify(accountService, never()).delete(account);
        verify(avatarStorageService, never()).deleteAvatar(any());
    }

    @Test
    void deleteUser_rejectsAdminTarget() {
        Account account = account("ADMIN");
        User user = user(account);
        when(userRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(user));

        AppException ex = assertThrows(AppException.class, () -> userService.deleteUser(ACCOUNT_ID));

        assertEquals(ErrorCode.AUTH_FORBIDDEN, ex.getErrorCode());
        assertEquals(HttpStatus.FORBIDDEN, ex.getHttpStatus());
        verify(refreshTokenRepository, never()).deleteByAccountId(any());
        verify(userRepository, never()).delete(user);
        verify(accountService, never()).delete(account);
        verify(avatarStorageService, never()).deleteAvatar(any());
    }

    @Test
    void deleteUser_throwsNotFound_whenAccountMissing() {
        when(userRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.empty());

        AppException ex = assertThrows(AppException.class, () -> userService.deleteUser(ACCOUNT_ID));

        assertEquals(ErrorCode.USER_NOT_FOUND, ex.getErrorCode());
        assertEquals(HttpStatus.NOT_FOUND, ex.getHttpStatus());
        verify(userRepository, never()).delete(any(User.class));
        verify(accountService, never()).delete(any());
    }

    @Test
    void deleteUser_mapsRelatedDataConflict() {
        Account account = account("RENTER");
        User user = user(account);
        when(userRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(user));
        doThrow(new DataIntegrityViolationException("foreign key")).when(userRepository).flush();

        AppException ex = assertThrows(AppException.class, () -> userService.deleteUser(ACCOUNT_ID));

        assertEquals(ErrorCode.USER_DELETE_CONFLICT, ex.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, ex.getHttpStatus());
        verify(accountService, never()).delete(account);
        verify(avatarStorageService, never()).deleteAvatar(any());
    }

    private Account account(String role) {
        Account account = new Account();
        account.setId(ACCOUNT_ID);
        account.setUsername("minhanh");
        account.setPasswordHash("old-hash");
        account.setRole(role);
        account.setStatus("ACTIVE");
        return account;
    }

    private User user(Account account) {
        User user = new User();
        user.setId(USER_ID);
        user.setAccount(account);
        user.setFullName("Nguyễn Văn An");
        user.setEmail("an@example.com");
        user.setPhone("0912345678");
        user.setAddress("Hà Nội");
        return user;
    }

    private UserResponse response(String role, String status, String fullName, String phone, String address) {
        return new UserResponse(ACCOUNT_ID, USER_ID, "minhanh", role, status, fullName, "an@example.com",
                phone, address, null, LocalDateTime.now(), LocalDateTime.now(), null);
    }
}
