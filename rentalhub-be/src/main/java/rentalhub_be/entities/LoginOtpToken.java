package rentalhub_be.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "LoginOtpTokens")
@Getter
@Setter
@NoArgsConstructor
public class LoginOtpToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "Id")
    private Long id;

    @Column(name = "Purpose", nullable = false, length = 32)
    private String purpose;

    @Column(name = "Target", nullable = false, length = 254)
    private String target;

    @Column(name = "Payload", nullable = false, columnDefinition = "json")
    private String payload;

    @Column(name = "OtpKeyHash", nullable = false, length = 32, unique = true)
    private byte[] otpKeyHash;

    @Column(name = "TempToken", nullable = false, length = 36, unique = true)
    private String tempToken;

    @Column(name = "ExpiresAt", nullable = false)
    private LocalDateTime expiresAt;

    @Column(name = "AttemptCount", nullable = false)
    private int attemptCount;

    @Column(name = "CreatedAt", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;
}
