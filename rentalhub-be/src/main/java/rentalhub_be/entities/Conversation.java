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
 * Hội thoại chat 1-1 giữa người thuê và chủ trọ — bảng `ChatConversations`
 * có sẵn từ V1 (schema cũ của dự án, chữ hoa cách nhau).
 *
 * <p>Mỗi cặp (OwnerId, RenterId) là duy nhất: dù hai người trao đổi qua nhiều
 * tin đăng khác nhau thì vẫn chỉ có một hội thoại. {@code post} là ngữ cảnh
 * tin đăng gần nhất; ngữ cảnh của từng tin nhắn nằm ở {@code ChatMessage.post}.
 * Hai cột LastReadAt phục vụ đánh dấu đã đọc để đếm tin chưa đọc.
 */
@Entity
@Table(
        name = "ChatConversations",
        uniqueConstraints = @UniqueConstraint(
                name = "UQ_ChatConversations_Owner_Renter",
                columnNames = { "OwnerId", "RenterId" }))
@Getter
@Setter
@NoArgsConstructor
public class Conversation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "Id")
    private Long id;

    /** Tin đăng đang được tham chiếu gần nhất — xóa tin chỉ gỡ ngữ cảnh, không xóa hội thoại. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "PostId")
    private Post post;

    /** Người thuê trong hội thoại. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "RenterId", nullable = false)
    private User renter;

    /** Chủ trọ trong hội thoại — cố định theo cặp người dùng. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "OwnerId", nullable = false)
    private User owner;

    @Generated(event = EventType.INSERT)
    @Column(name = "CreatedAt", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;

    /** Thời điểm hoạt động cuối (tin nhắn mới nhất); service cập nhật khi gửi tin. */
    @Column(name = "UpdatedAt", nullable = false, insertable = false, updatable = true)
    private LocalDateTime updatedAt;

    /** Mốc chủ trọ đã đọc tin nhắn — null là chưa đọc gì. */
    @Column(name = "OwnerLastReadAt")
    private LocalDateTime ownerLastReadAt;

    /** Mốc người thuê đã đọc tin nhắn — null là chưa đọc gì. */
    @Column(name = "RenterLastReadAt")
    private LocalDateTime renterLastReadAt;
}
