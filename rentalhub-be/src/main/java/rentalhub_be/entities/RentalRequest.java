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
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

@Entity
@Table(name = "RentalRequests")
@Getter
@Setter
@NoArgsConstructor
public class RentalRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "Id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "RoomId", nullable = false)
    private Room room;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "RenterId", nullable = false)
    private User renter;

    @Column(name = "RequestType", nullable = false, length = 30)
    private String requestType;

    @Column(name = "Status", nullable = false, length = 25)
    private String status;

    /** Chủ trọ đã đọc yêu cầu này chưa — dùng cho badge thông báo. */
    @Column(name = "IsRead", nullable = false)
    private boolean read;

    @Column(name = "Note", columnDefinition = "TEXT")
    private String note;

    @Generated(event = EventType.INSERT)
    @Column(name = "SentAt", nullable = false, insertable = false, updatable = false)
    private LocalDateTime sentAt;

    @Column(name = "UpdatedAt")
    private LocalDateTime updatedAt;
}
