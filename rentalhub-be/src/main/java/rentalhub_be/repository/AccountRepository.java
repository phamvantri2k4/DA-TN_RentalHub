package rentalhub_be.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import rentalhub_be.entities.Account;

public interface AccountRepository extends JpaRepository<Account, Long> {

    boolean existsByUsername(String username);
}
