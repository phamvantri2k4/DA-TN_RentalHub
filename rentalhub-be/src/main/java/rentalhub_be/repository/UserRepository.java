package rentalhub_be.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import rentalhub_be.entities.User;

public interface UserRepository extends JpaRepository<User, Long> {
    boolean existsByEmail(String email);

    boolean existsByPhone(String phone);
}
