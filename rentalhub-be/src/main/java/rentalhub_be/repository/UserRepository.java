package rentalhub_be.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import rentalhub_be.entities.User;

public interface UserRepository extends JpaRepository<User, Long> {
    boolean existsByEmail(String email);

    boolean existsByPhone(String phone);

    Optional<User> findByEmail(String email);

    Optional<User> findByAccountId(Long accountId);
}
