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

@Entity
@Table(name = "RentalContracts")
@Getter
@Setter
@NoArgsConstructor
public class RentalContract {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "Id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "RentalRequestId", nullable = false)
    private RentalRequest rentalRequest;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "RoomId", nullable = false)
    private Room room;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "OwnerId", nullable = false)
    private User owner;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "RenterId", nullable = false)
    private User renter;

    @Column(name = "StartDate", nullable = false)
    private LocalDateTime startDate;

    @Column(name = "EndDate")
    private LocalDateTime endDate;

    @Column(name = "MonthlyPrice", nullable = false, precision = 18, scale = 2)
    private BigDecimal monthlyPrice;

    @Column(name = "Deposit", nullable = false, precision = 18, scale = 2)
    private BigDecimal deposit;

    @Column(name = "PaymentDueDay")
    private Integer paymentDueDay;

    @Column(name = "Terms", nullable = false, columnDefinition = "TEXT")
    private String terms;

    @Column(name = "Status", nullable = false, length = 25)
    private String status;

    /** Thời điểm kết thúc kỳ thuê thực tế (V21) — dùng xác minh đánh giá sau khi ở. */
    @Column(name = "EndedAt")
    private LocalDateTime endedAt;

    @Generated(event = EventType.INSERT)
    @Column(name = "CreatedAt", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "UpdatedAt")
    private LocalDateTime updatedAt;
}
