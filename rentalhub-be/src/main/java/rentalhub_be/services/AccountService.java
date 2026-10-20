package rentalhub_be.services;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import rentalhub_be.entities.Account;

public interface AccountService {

    Optional<Account> findById(Long accountId);

    Optional<Account> findByUsername(String username);

    Optional<Account> findByIdForUpdate(Long accountId);

    Optional<Account> findByUsernameForUpdate(String username);

    Optional<Account> findAccountByUserEmailForUpdate(String email);

    List<Long> findIdsReadyForDeletion(LocalDateTime now);

    boolean existsByUsername(String username);

    boolean existsByRole(String role);

    boolean isActive(Long accountId);

    Account save(Account account);

    void delete(Account account);

    Account getActiveAccount(Long accountId);
}
