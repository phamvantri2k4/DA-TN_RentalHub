package rentalhub_be.repository;

import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import rentalhub_be.entities.RefreshToken;

@Repository
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    Optional<RefreshToken> findByTokenHash(byte[] tokenHash);

    @Modifying
    @Query("DELETE FROM RefreshToken WHERE account.id = :accountId")
    int deleteByAccountId(@Param("accountId") Long accountId);

    @Modifying
    @Query("DELETE FROM RefreshToken WHERE expiresAt < :expiry")
    int deleteByExpiresAtBefore(@Param("expiry") LocalDateTime expiry);
}
