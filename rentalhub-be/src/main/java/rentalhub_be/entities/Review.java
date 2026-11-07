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

/**
 * Đánh giá uy tín chủ trọ sau kỳ thuê đã được xác minh — bảng `Reviews` có sẵn từ V1,
 * bổ sung cột ở V25.
 *
 * <p>Review gắn trực tiếp với {@code RentalContract + ReviewerUserId (tenant) + OwnerId},
 * KHÔNG phụ thuộc Post/Room: xóa bài đăng, xóa phòng hay đăng lại đều không ảnh hưởng
 * review. RoomId/RoomName chỉ là snapshot tham chiếu lịch sử (không có khoá ngoại).
 */
@Entity
@Table(name = "Reviews")
@Getter
@Setter
@NoArgsConstructor
public class Review {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "Id")
    private Long id;

    /** Hợp đồng dùng để xác minh quyền đánh giá — unique, mỗi hợp đồng một review. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "RentalContractId", nullable = false, unique = true)
    private RentalContract rentalContract;

    /** Người đánh giá — cột `ReviewerUserId` (V1), tự suy ra từ hợp đồng. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ReviewerUserId", nullable = false)
    private User tenant;

    /** Chủ trọ được đánh giá — cột `OwnerId` (V25), tự suy ra từ hợp đồng. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "OwnerId", nullable = false)
    private User owner;

    /** Snapshot phòng tại thời điểm đánh giá — chỉ phục vụ thống kê lịch sử. */
    @Column(name = "RoomId")
    private Long roomId;

    @Column(name = "RoomName", length = 150)
    private String roomName;

    @Column(name = "Rating", nullable = false)
    private Integer rating;

    /** Đánh giá riêng cho chủ trọ (V1, nullable) — có thể bỏ trống. */
    @Column(name = "OwnerRating")
    private Integer ownerRating;

    @Column(name = "Comment", nullable = false, columnDefinition = "TEXT")
    private String comment;

    @Column(name = "Status", nullable = false, length = 20)
    private String status;

    @Generated(event = EventType.INSERT)
    @Column(name = "CreatedAt", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "UpdatedAt")
    private LocalDateTime updatedAt;
}
