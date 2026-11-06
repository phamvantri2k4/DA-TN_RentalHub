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
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

/**
 * Một bản ghi ghi nhận thanh toán cho hóa đơn (bảng `UtilityBillPayments`,
 * V1). Mỗi lần chủ trọ xác nhận đã nhận tiền của người thuê là một dòng
 * ledger: có thể nhiều dòng cho cùng hóa đơn (thanh toán một phần nhiều lần).
 * `TransactionReference` UNIQUE (nullable) dùng làm khóa idempotency.
 */
@Entity
@Table(name = "UtilityBillPayments")
@Getter
@Setter
@NoArgsConstructor
public class UtilityBillPayment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "Id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "UtilityBillId", nullable = false)
    private Invoice invoice;

    /** Người thanh toán (thường là người thuê của hợp đồng). */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "PaidByUserId", nullable = false)
    private User paidBy;

    @Column(name = "Amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal amount;

    /** CASH / BANK_TRANSFER / VNPAY / OTHER (CHECK constraint). */
    @Column(name = "PaymentMethod", nullable = false, length = 30)
    private String paymentMethod;

    /** PENDING / SUCCESS / FAILED / REFUNDED (CHECK constraint). */
    @Column(name = "Status", nullable = false, length = 20)
    private String status;

    /** Mã tham chiếu giao dịch; UNIQUE nhưng nullable (nhiều NULL hợp lệ). */
    @Column(name = "TransactionReference", length = 191)
    private String transactionReference;

    /** Thời điểm giao dịch thanh toán theo chủ trọ khai. */
    @Column(name = "PaidAt")
    private LocalDateTime paidAt;

    @Generated(event = EventType.INSERT)
    @Column(name = "CreatedAt", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "Note", length = 500)
    private String note;
}
