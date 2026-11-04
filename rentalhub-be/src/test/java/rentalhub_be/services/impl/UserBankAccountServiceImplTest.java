package rentalhub_be.services.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import rentalhub_be.entities.UserBankAccount;
import rentalhub_be.repository.UserBankAccountRepository;

class UserBankAccountServiceImplTest {

    private static final Long OWNER_ID = 7L;

    private UserBankAccountRepository userBankAccountRepository;
    private UserBankAccountServiceImpl userBankAccountService;

    @BeforeEach
    void setUp() {
        userBankAccountRepository = mock(UserBankAccountRepository.class);
        userBankAccountService = new UserBankAccountServiceImpl(userBankAccountRepository);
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
}