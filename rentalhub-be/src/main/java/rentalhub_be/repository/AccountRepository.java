package rentalhub_be.repository;

import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import rentalhub_be.entities.Account;

public interface AccountRepository extends JpaRepository<Account, Long> {

    boolean existsByUsername(String username);

    boolean existsByIdAndStatus(Long id, String status);

    Optional<Account> findByUsername(String username);

    Optional<Account> findFirstByRole(String role);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Account a WHERE a.id = :accountId")
    Optional<Account> findByIdForUpdate(@Param("accountId") Long accountId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Account a WHERE a.username = :username")
    Optional<Account> findByUsernameForUpdate(@Param("username") String username);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u.account FROM User u WHERE u.email = :email")
    Optional<Account> findAccountByUserEmailForUpdate(@Param("email") String email);

    @Query("SELECT a.id FROM Account a WHERE a.status = :status AND a.deletionScheduledAt <= :now")
    List<Long> findIdsReadyForDeletion(@Param("status") String status, @Param("now") LocalDateTime now);
}
