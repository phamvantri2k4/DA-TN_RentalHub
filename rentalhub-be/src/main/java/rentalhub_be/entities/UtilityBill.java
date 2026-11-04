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
 * Bản ghi tính điện nước của một phòng cho một kỳ thanh toán (tháng/năm).
 * Đơn giá, số người thuê và chỉ số điện được chốt tại thời điểm tính;
 * một phòng chỉ có một bản ghi cho mỗi kỳ (UQ_UtilityBills_RoomPeriod).
 */
@Entity
@Table(name = "RoomUtilityBills")
@Getter
@Setter
@NoArgsConstructor
public class UtilityBill {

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

    @Column(name = "PeriodMonth", nullable = false)
    private Integer periodMonth;

    @Column(name = "PeriodYear", nullable = false)
    private Integer periodYear;

    /** Chỉ số điện đầu kỳ; kỳ sau tự lấy từ chỉ số cuối kỳ trước. */
    @Column(name = "PreviousElectricityIndex", nullable = false, precision = 12, scale = 2)
    private BigDecimal previousElectricityIndex;

    @Column(name = "CurrentElectricityIndex", nullable = false, precision = 12, scale = 2)
    private BigDecimal currentElectricityIndex;

    @Column(name = "ElectricityUnitPrice", nullable = false, precision = 18, scale = 2)
    private BigDecimal electricityUnitPrice;

    @Column(name = "WaterUnitPrice", nullable = false, precision = 18, scale = 2)
    private BigDecimal waterUnitPrice;

    /** Số người thuê chốt tại thời điểm tính tiền nước. */
    @Column(name = "TenantCount", nullable = false)
    private Integer tenantCount;

    @Column(name = "ElectricityAmount", nullable = false, precision = 18, scale = 2)
    private BigDecimal electricityAmount;

    @Column(name = "WaterAmount", nullable = false, precision = 18, scale = 2)
    private BigDecimal waterAmount;

    @Column(name = "TotalAmount", nullable = false, precision = 18, scale = 2)
    private BigDecimal totalAmount;

    /** Chủ trọ xác nhận kỳ này không phát sinh điện nước (tổng 0 đã chốt). */
    @Column(name = "NoChargeConfirmed", nullable = false)
    private boolean noChargeConfirmed;

    @Generated(event = EventType.INSERT)
    @Column(name = "CreatedAt", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "UpdatedAt")
    private LocalDateTime updatedAt;
}
