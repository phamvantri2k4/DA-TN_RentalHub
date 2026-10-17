package rentalhub_be.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import rentalhub_be.entities.Account;

public interface AccountRepository extends JpaRepository<Account, Long> {

    boolean existsByUsername(String username);

    Optional<Account> findByUsername(String username);

    Optional<Account> findFirstByRole(String role);
}
