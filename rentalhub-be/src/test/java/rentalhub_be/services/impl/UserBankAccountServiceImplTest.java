package rentalhub_be.services.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.entities.User;
import rentalhub_be.entities.UserBankAccount;
import rentalhub_be.repository.UserBankAccountRepository;
import rentalhub_be.services.UserService;

class UserBankAccountServiceImplTest {

    private static final Long OWNER_ACCOUNT_ID = 1L;
    private static final Long OWNER_ID = 7L;

    private UserBankAccountRepository userBankAccountRepository;
    private UserService userService;
    private UserBankAccountServiceImpl userBankAccountService;

    @BeforeEach
    void setUp() {
        userBankAccountRepository = mock(UserBankAccountRepository.class);
        userService = mock(UserService.class);
        userBankAccountService = new UserBankAccountServiceImpl(
                userBankAccountRepository, userService, new rentalhub_be.mapper.BankAccountMapper());

        User owner = new User();
        owner.setId(OWNER_ID);
        when(userService.findByAccountId(OWNER_ACCOUNT_ID)).thenReturn(Optional.of(owner));
    }

    @Test
    void readDefaultBankAccount_noAccount_returnsEmpty() {
        when(userBankAccountRepository.findDefaultByUserId(OWNER_ID)).thenReturn(List.of());

        assertTrue(userBankAccountService.readDefaultBankAccount(OWNER_ID).isEmpty());
        verify(userBankAccountRepository).findDefaultByUserId(OWNER_ID);
    }

    @Test
    void readDefaultBankAccount_singleAccount_returnsIt() {
        UserBankAccount account = new UserBankAccount();
        when(userBankAccountRepository.findDefaultByUserId(OWNER_ID)).thenReturn(List.of(account));

        Optional<UserBankAccount> result = userBankAccountService.readDefaultBankAccount(OWNER_ID);

        assertSame(account, result.orElseThrow());
    }

    @Test
    void readDefaultBankAccount_multipleAccounts_returnsFirst() {
        UserBankAccount first = new UserBankAccount();
        UserBankAccount second = new UserBankAccount();
        when(userBankAccountRepository.findDefaultByUserId(OWNER_ID))
                .thenReturn(List.of(first, second));

        assertEquals(first, userBankAccountService.readDefaultBankAccount(OWNER_ID).orElseThrow());
    }

    @Test
    void upsert_accountDoesNotExist_createsDefault() {
        when(userBankAccountRepository.findDefaultByUserId(OWNER_ID)).thenReturn(List.of());
        when(userBankAccountRepository.save(any(UserBankAccount.class)))
                .thenAnswer(invocation -> {
                    UserBankAccount saved = invocation.getArgument(0);
                    saved.setId(100L); // JPA IDENTITY gán id khi insert — giả lập ở mức mock.
                    return saved;
                });

        var result = userBankAccountService.upsertDefaultBankAccount(OWNER_ACCOUNT_ID,
                new rentalhub_be.dto.bankaccount.BankAccountRequest(
                        "ICB", "Vietcombank", "1017588888", "Nguyen Van A"));

        assertEquals("ICB", result.bankId());
        assertEquals("1017588888", result.bankAccountNo());
        assertEquals("Nguyen Van A", result.bankAccountName());
        assertTrue(result.isDefault());
        assertEquals(100L, result.id());
        verify(userBankAccountRepository).save(any(UserBankAccount.class));
    }

    @Test
    void upsert_existingDefault_overwritesIt() {
        UserBankAccount existing = new UserBankAccount();
        existing.setId(99L);
        existing.setBankId("OLD");
        existing.setBankAccountNo("111");
        when(userBankAccountRepository.findDefaultByUserId(OWNER_ID)).thenReturn(List.of(existing));

        var result = userBankAccountService.upsertDefaultBankAccount(OWNER_ACCOUNT_ID,
                new rentalhub_be.dto.bankaccount.BankAccountRequest(
                        "TPB", "TPBank", "555", null));

        assertEquals("TPB", result.bankId());
        assertEquals("555", result.bankAccountNo());
        assertEquals("TPB", existing.getBankId());
        assertEquals("555", existing.getBankAccountNo());
    }

    @Test
    void upsert_blankBankIdOrAccountNo_throwsInvalid() {
        assertThrows(AppException.class,
                () -> userBankAccountService.upsertDefaultBankAccount(OWNER_ACCOUNT_ID,
                        new rentalhub_be.dto.bankaccount.BankAccountRequest(
                                " ", null, "", null)));
        verify(userBankAccountRepository, never()).save(any());
    }

    @Test
    void delete_noAccount_throwsNotFound() {
        when(userBankAccountRepository.findDefaultByUserId(OWNER_ID)).thenReturn(List.of());

        assertThrows(AppException.class,
                () -> userBankAccountService.deleteDefaultBankAccount(OWNER_ACCOUNT_ID));
    }

    @Test
    void delete_existingAccount_deletesIt() {
        UserBankAccount account = new UserBankAccount();
        when(userBankAccountRepository.findDefaultByUserId(OWNER_ID)).thenReturn(List.of(account));

        userBankAccountService.deleteDefaultBankAccount(OWNER_ACCOUNT_ID);

        verify(userBankAccountRepository).delete(account);
    }
}