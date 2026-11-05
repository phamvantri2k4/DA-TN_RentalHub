package rentalhub_be.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import rentalhub_be.entities.PaymentReminderEmailLog;

public interface PaymentReminderEmailLogRepository
        extends JpaRepository<PaymentReminderEmailLog, Long> {

    /** Log idempotency của một email logic theo (hợp đồng, kỳ, loại). */
    Optional<PaymentReminderEmailLog> findByRentalContract_IdAndBillingYearAndBillingMonthAndEmailType(
            Long contractId, Integer billingYear, Integer billingMonth, String emailType);

    /** Log nhắc chủ trọ cần gửi trong khung ngày (job hằng ngày). */
    List<PaymentReminderEmailLog> findByEmailStatusInAndDueDateBetween(
            List<String> statuses, LocalDateTime from, LocalDateTime to);

    /** Email FAILED của một loại còn lượt retry, lần thử cuối cách đây đủ lâu. */
    List<PaymentReminderEmailLog>
            findByEmailTypeAndEmailStatusAndLastAttemptAtBeforeAndAttemptCountLessThan(
                    String emailType, String emailStatus, LocalDateTime lastAttemptBefore,
                    Integer maxAttempts);

    /** Log SENDING treo (crash giữa chừng) để thu hồi về FAILED. */
    List<PaymentReminderEmailLog> findByEmailStatusAndLastAttemptAtBefore(
            String emailStatus, LocalDateTime lastAttemptBefore);
}
