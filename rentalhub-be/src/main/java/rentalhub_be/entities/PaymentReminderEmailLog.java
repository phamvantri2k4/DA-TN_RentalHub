package rentalhub_be.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Log email cho một hợp đồng/kỳ (email hóa đơn cho người thuê hoặc email nhắc
 * chủ trọ tính điện nước). Dùng làm log idempotency: unique theo
 * (hợp đồng, năm, tháng, loại email) bảo đảm mỗi email logic chỉ có một bản
 * ghi; trạng thái và số lần thử phục vụ retry tối đa 5 lần cách 15 phút.
 */
@Entity
@Table(name = "PaymentReminderEmailLogs")
@Getter
@Setter
@NoArgsConstructor
public class PaymentReminderEmailLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "Id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "RentalContractId", nullable = false)
    private RentalContract rentalContract;

    @Column(name = "BillingMonth", nullable = false)
    private Integer billingMonth;

    @Column(name = "BillingYear", nullable = false)
    private Integer billingYear;

    @Column(name = "RecipientEmail", nullable = false, length = 254)
    private String recipientEmail;

    /** Loại email: INVOICE_ISSUED, OWNER_UTILITY_REMINDER hoặc RENTER_OVERDUE_REMINDER. */
    @Column(name = "EmailType", nullable = false, length = 30)
    private String emailType;

    @Column(name = "DueDate", nullable = false)
    private LocalDateTime dueDate;

    @Column(name = "SentAt")
    private LocalDateTime sentAt;

    @Column(name = "EmailStatus", nullable = false, length = 20)
    private String emailStatus;

    @Column(name = "AttemptCount", nullable = false)
    private Integer attemptCount;

    @Column(name = "LastAttemptAt")
    private LocalDateTime lastAttemptAt;

    @Column(name = "FailureReason", length = 500)
    private String failureReason;
}
