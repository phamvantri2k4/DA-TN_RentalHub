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
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.dto.users.UpdateUserRequest;
import rentalhub_be.dto.users.UserResponse;
import rentalhub_be.entities.Account;
import rentalhub_be.entities.User;
import rentalhub_be.mapper.UserMapper;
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
    private UserServiceImpl userService;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        accountService = mock(AccountService.class);
        userMapper = mock(UserMapper.class);
        userService = new UserServiceImpl(
                userRepository,
                accountService,
                userMapper,
                mock(OtpService.class),
                mock(EmailService.class),
                mock(AvatarStorageService.class),
                mock(PasswordEncoder.class));
    }

    @Test
    void updateUser_updatesFieldsAndRole_whenPhoneUnchanged() {
        Account account = account("RENTER");
        User user = user(account);
        when(userRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(user));

        UserResponse expected = response("OWNER", "Nguyễn Văn Bình", "0912345678", "Hà Nội");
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

    private Account account(String role) {
        Account account = new Account();
        account.setId(ACCOUNT_ID);
        account.setUsername("minhanh");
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

    private UserResponse response(String role, String fullName, String phone, String address) {
        return new UserResponse(ACCOUNT_ID, USER_ID, "minhanh", role, "ACTIVE", fullName, "an@example.com",
                phone, address, null, LocalDateTime.now(), LocalDateTime.now(), null);
    }
}
