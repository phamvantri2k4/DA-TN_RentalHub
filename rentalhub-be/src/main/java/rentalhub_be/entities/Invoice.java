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
 * Hóa đơn tháng theo hợp đồng; ánh xạ bảng `UtilityBills` (V1) kèm các khoản
 * tiền chốt tại thời điểm tạo (V23/V24). Một hợp đồng chỉ có một hóa đơn cho
 * mỗi kỳ (UQ_UtilityBills_Contract_Period). Trạng thái PENDING_UTILITY nghĩa
 * là hóa đơn đã lập nhưng chưa phát hành vì thiếu điện nước đã lưu/xác nhận.
 */
@Entity
@Table(name = "UtilityBills")
@Getter
@Setter
@NoArgsConstructor
public class Invoice {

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

    /** Thời điểm phát hành; null khi hóa đơn còn chờ điện nước. */
    @Column(name = "IssuedAt")
    private LocalDateTime issuedAt;

    @Column(name = "DueDate", nullable = false)
    private LocalDateTime dueDate;

    @Column(name = "Status", nullable = false, length = 20)
    private String status;

    @Column(name = "PaidAt")
    private LocalDateTime paidAt;

    @Column(name = "Note", length = 500)
    private String note;

    /** Tiền thuê chốt theo hợp đồng tại thời điểm tạo. */
    @Column(name = "RentAmount", nullable = false, precision = 18, scale = 2)
    private BigDecimal rentAmount;

    @Column(name = "ElectricityAmount", precision = 18, scale = 2)
    private BigDecimal electricityAmount;

    @Column(name = "WaterAmount", precision = 18, scale = 2)
    private BigDecimal waterAmount;

    @Column(name = "TotalAmount", precision = 18, scale = 2)
    private BigDecimal totalAmount;

    @Generated(event = EventType.INSERT)
    @Column(name = "CreatedAt", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "UpdatedAt")
    private LocalDateTime updatedAt;
}
