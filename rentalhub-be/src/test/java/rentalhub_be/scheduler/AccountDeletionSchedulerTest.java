package rentalhub_be.scheduler;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import rentalhub_be.services.AccountService;
import rentalhub_be.services.UserService;

class AccountDeletionSchedulerTest {

    private AccountService accountService;
    private UserService userService;
    private AccountDeletionScheduler scheduler;

    @BeforeEach
    void setUp() {
        accountService = mock(AccountService.class);
        userService = mock(UserService.class);
        scheduler = new AccountDeletionScheduler(accountService, userService);
    }

    @Test
    void purgeExpiredAccounts_processesEveryAccountAndContinuesAfterFailure() {
        when(accountService.findIdsReadyForDeletion(any(LocalDateTime.class)))
                .thenReturn(List.of(1L, 2L, 3L));
        when(userService.purgeExpiredAccount(eq(1L), any(LocalDateTime.class))).thenReturn(true);
        when(userService.purgeExpiredAccount(eq(2L), any(LocalDateTime.class)))
                .thenThrow(new IllegalStateException("database error"));
        when(userService.purgeExpiredAccount(eq(3L), any(LocalDateTime.class))).thenReturn(false);

        assertDoesNotThrow(() -> scheduler.purgeExpiredAccounts());

        verify(userService).purgeExpiredAccount(eq(1L), any(LocalDateTime.class));
        verify(userService).purgeExpiredAccount(eq(2L), any(LocalDateTime.class));
        verify(userService).purgeExpiredAccount(eq(3L), any(LocalDateTime.class));
    }

    @Test
    void purgeExpiredAccounts_doesNothingWhenNoAccountIsReady() {
        when(accountService.findIdsReadyForDeletion(any(LocalDateTime.class))).thenReturn(List.of());

        assertDoesNotThrow(() -> scheduler.purgeExpiredAccounts());

        verifyNoInteractions(userService);
    }

    @Test
    void purgeExpiredAccounts_logsAndReturnsWhenLookupFails() {
        when(accountService.findIdsReadyForDeletion(any(LocalDateTime.class)))
                .thenThrow(new IllegalStateException("database error"));

        assertDoesNotThrow(() -> scheduler.purgeExpiredAccounts());

        verifyNoInteractions(userService);
    }
}
