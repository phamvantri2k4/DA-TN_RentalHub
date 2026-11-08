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
 * Báo cáo vi phạm một tin đăng — bảng `PostReports` có sẵn từ V1.
 *
 * <p>Reporter là người thuê báo tin đăng; admin xem, duyệt (PENDING →
 * REVIEWING → ACCEPTED/REJECTED) và có thể ẩn tin đăng vi phạm khi chấp nhận.
 * Xóa tin đăng bị chặn khi còn báo cáo (FK RESTRICT).
 */
@Entity
@Table(name = "PostReports")
@Getter
@Setter
@NoArgsConstructor
public class PostReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "Id")
    private Long id;

    /** Tin đăng bị báo cáo — FK RESTRICT: không xóa tin khi còn báo cáo. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "PostId", nullable = false)
    private Post post;

    /** Người gửi báo cáo. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ReporterUserId", nullable = false)
    private User reporter;

    /** Lý do ngắn gọn (VD: "Thông tin sai", "Spam"). */
    @Column(name = "Reason", nullable = false, length = 100)
    private String reason;

    /** Mô tả chi tiết — bắt buộc khi báo cáo spam/lừa đảo. */
    @Column(name = "Description", columnDefinition = "TEXT")
    private String description;

    /** PENDING / REVIEWING / ACCEPTED / REJECTED / CLOSED. */
    @Column(name = "Status", nullable = false, length = 30)
    private String status;

    /** Admin xử lý báo cáo — null khi chưa duyệt. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ReviewedByUserId")
    private User reviewedBy;

    /** Ghi chú của admin khi duyệt. */
    @Column(name = "ReviewNote", columnDefinition = "TEXT")
    private String reviewNote;

    @Generated(event = EventType.INSERT)
    @Column(name = "CreatedAt", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "ReviewedAt")
    private LocalDateTime reviewedAt;
}
