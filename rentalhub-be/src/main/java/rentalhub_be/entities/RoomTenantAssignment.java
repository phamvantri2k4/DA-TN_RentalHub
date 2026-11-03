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
 * Người thuê được chủ trọ nhập trực tiếp (không cần tài khoản trên hệ thống).
 * Bản ghi ACTIVE là người thuê hiện tại của phòng; bản ghi ENDED chỉ còn là lịch sử.
 */
@Entity
@Table(name = "RoomTenantAssignments")
@Getter
@Setter
@NoArgsConstructor
public class RoomTenantAssignment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "Id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "RoomId", nullable = false)
    private Room room;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "OwnerId", nullable = false)
    private User owner;

    @Column(name = "FullName", nullable = false, length = 150)
    private String fullName;

    @Column(name = "Phone", nullable = false, length = 30)
    private String phone;

    @Column(name = "Email", length = 254)
    private String email;

    @Column(name = "Note", length = 500)
    private String note;

    /** Phí phụ thu thỏa thuận khi thêm người ở vào giữa hợp đồng (không bắt buộc). */
    @Column(name = "AdditionalRent", precision = 18, scale = 2)
    private BigDecimal additionalRent;

    @Column(name = "StartDate")
    private LocalDateTime startDate;

    @Column(name = "MonthlyPrice", precision = 18, scale = 2)
    private BigDecimal monthlyPrice;

    @Column(name = "Deposit", precision = 18, scale = 2)
    private BigDecimal deposit;

    @Column(name = "PaymentDueDay")
    private Integer paymentDueDay;

    @Column(name = "Status", nullable = false, length = 20)
    private String status;

    @Column(name = "EndedAt")
    private LocalDateTime endedAt;

    @Generated(event = EventType.INSERT)
    @Column(name = "CreatedAt", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "UpdatedAt")
    private LocalDateTime updatedAt;
}
