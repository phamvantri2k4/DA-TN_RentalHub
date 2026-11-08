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
 * Thông báo trong ứng dụng cho một người dùng — bảng `Notifications` có sẵn
 * từ V1. Type mô tả loại sự kiện (VD: REPORT_RESOLVED, POST_HIDDEN),
 * RelatedType/RelatedId trỏ tới đối tượng liên quan để FE điều hướng.
 */
@Entity
@Table(name = "Notifications")
@Getter
@Setter
@NoArgsConstructor
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "Id")
    private Long id;

    /** Người nhận thông báo — FK CASCADE: xóa user xóa thông báo. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "UserId", nullable = false)
    private User user;

    /** Loại thông báo (VD: REPORT_RESOLVED, POST_HIDDEN, EMAIL_SENT). */
    @Column(name = "Type", nullable = false, length = 50)
    private String type;

    @Column(name = "Message", nullable = false, length = 1000)
    private String message;

    /** Loại đối tượng liên quan (VD: POST, REPORT) — tùy chọn. */
    @Column(name = "RelatedType", length = 50)
    private String relatedType;

    /** Id đối tượng liên quan — tùy chọn. */
    @Column(name = "RelatedId")
    private Long relatedId;

    /** Đã đọc hay chưa (0/1). */
    @Column(name = "IsRead", nullable = false)
    private boolean read;

    @Generated(event = EventType.INSERT)
    @Column(name = "CreatedAt", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;
}
