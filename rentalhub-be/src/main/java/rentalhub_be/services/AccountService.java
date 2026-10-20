package rentalhub_be.services;

import java.util.Optional;
import rentalhub_be.entities.Account;

public interface AccountService {

    Optional<Account> findById(Long accountId);

    Optional<Account> findByUsername(String username);

    boolean existsByUsername(String username);

    boolean existsByRole(String role);

    Account save(Account account);

    void delete(Account account);

    Account getActiveAccount(Long accountId);
}
