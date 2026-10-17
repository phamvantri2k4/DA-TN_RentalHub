package rentalhub_be.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import rentalhub_be.entities.LoginOtpToken;

@Repository
public interface LoginOtpTokenRepository extends JpaRepository<LoginOtpToken, Long> {

    Optional<LoginOtpToken> findByTempToken(String tempToken);

    List<LoginOtpToken> findByPurposeAndTarget(String purpose, String target);

    @Modifying
    @Query("DELETE FROM LoginOtpToken WHERE expiresAt < :expiry")
    int deleteByExpiresAtBefore(@Param("expiry") LocalDateTime expiry);

    @Modifying
    @Query("UPDATE LoginOtpToken SET attemptCount = attemptCount + 1 "
            + "WHERE tempToken = :tempToken AND attemptCount < :maxAttempts")
    int incrementAttempts(@Param("tempToken") String tempToken,
            @Param("maxAttempts") int maxAttempts);

    @Modifying
    @Query("DELETE FROM LoginOtpToken WHERE tempToken = :tempToken")
    int deleteByTempToken(@Param("tempToken") String tempToken);

    @Modifying
    @Query(value = """
            UPDATE IGNORE LoginOtpTokens
            SET OtpKeyHash = :otpKeyHash,
                ExpiresAt = :expiresAt,
                AttemptCount = 0
            WHERE TempToken = :tempToken AND Purpose = :purpose
            """, nativeQuery = true)
    int refreshOtp(@Param("tempToken") String tempToken,
            @Param("purpose") String purpose,
            @Param("otpKeyHash") byte[] otpKeyHash,
            @Param("expiresAt") LocalDateTime expiresAt);

    @Modifying
    @Query(value = """
            INSERT IGNORE INTO LoginOtpTokens
                (Purpose, Target, Payload, OtpKeyHash, TempToken, ExpiresAt, AttemptCount, CreatedAt)
            VALUES
                (:purpose, :target, :payload, :otpKeyHash, :tempToken, :expiresAt, 0, CURRENT_TIMESTAMP(6))
            """, nativeQuery = true)
    int insertIfOtpUnique(@Param("purpose") String purpose,
            @Param("target") String target,
            @Param("payload") String payload,
            @Param("otpKeyHash") byte[] otpKeyHash,
            @Param("tempToken") String tempToken,
            @Param("expiresAt") LocalDateTime expiresAt);
}
