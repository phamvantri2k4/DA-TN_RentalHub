package rentalhub_be.repository;

import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import rentalhub_be.entities.User;

public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT user FROM User user WHERE user.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") Long id);

    boolean existsByEmail(String email);

    boolean existsByEmailAndIdNot(String email, Long id);

    boolean existsByPhone(String phone);

    boolean existsByPhoneAndIdNot(String phone, Long id);

    boolean existsByAvatarUrlAndIdNot(String avatarUrl, Long id);

    Optional<User> findByEmail(String email);

    Optional<User> findByAccountId(Long accountId);

    long countByAccount_Role(String role);

    List<User> findByAccount_RoleOrderByFullNameAsc(String role);

    long countByAccount_Status(String status);

    long countByCreatedAtGreaterThanEqual(java.time.LocalDateTime dateTime);

    /** Số tài khoản được tạo trong kỳ báo cáo [from, to). */
    long countByCreatedAtGreaterThanEqualAndCreatedAtLessThan(
            java.time.LocalDateTime from, java.time.LocalDateTime to);
}
