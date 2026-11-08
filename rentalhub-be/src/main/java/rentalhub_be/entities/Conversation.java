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
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

/**
 * Hội thoại chat giữa người thuê và chủ trọ quanh một tin đăng — bảng
 * `ChatConversations` có sẵn từ V1 (schema cũ của dự án, chữ hoa cách nhau).
 *
 * <p>Mỗi cặp (PostId, RenterId) là duy nhất: người thuê bấm "Nhắn tin" trên
 * tin đăng nhiều lần cũng chỉ mở lại đúng một hội thoại. Owner suy ra từ
 * {@code post.getRoom().getHostel().getOwner()}; hai cột LastReadAt phục vụ
 * đánh dấu đã đọc để đếm tin chưa đọc.
 */
@Entity
@Table(
        name = "ChatConversations",
        uniqueConstraints = @UniqueConstraint(
                name = "UQ_ChatConversations_Post_Renter",
                columnNames = { "PostId", "RenterId" }))
@Getter
@Setter
@NoArgsConstructor
public class Conversation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "Id")
    private Long id;

    /** Tin đăng làm chủ đề hội thoại — xóa tin sẽ xóa hội thoại (FK CASCADE). */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "PostId", nullable = false)
    private Post post;

    /** Người thuê mở hội thoại. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "RenterId", nullable = false)
    private User renter;

    @Generated(event = EventType.INSERT)
    @Column(name = "CreatedAt", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;

    /** DB tự quản: DEFAULT CURRENT_TIMESTAMP + ON UPDATE CURRENT_TIMESTAMP. */
    @Column(name = "UpdatedAt", insertable = false, updatable = false)
    private LocalDateTime updatedAt;

    /** Mốc chủ trọ đã đọc tin nhắn — null là chưa đọc gì. */
    @Column(name = "OwnerLastReadAt")
    private LocalDateTime ownerLastReadAt;

    /** Mốc người thuê đã đọc tin nhắn — null là chưa đọc gì. */
    @Column(name = "RenterLastReadAt")
    private LocalDateTime renterLastReadAt;
}
