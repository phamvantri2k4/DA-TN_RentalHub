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
 * Một tin nhắn trong hội thoại AI tìm phòng. CriteriaJson lưu tiêu chí cấu trúc của lượt
 * (bản đồ tiêu chí) để lượt sau có thể "nới / siết" mà không phải nhắc lại toàn bộ.
 */
@Entity
@Table(name = "AiSearchMessages")
@Getter
@Setter
@NoArgsConstructor
public class AiSearchMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "Id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ConversationId", nullable = false)
    private AiSearchConversation conversation;

    /** USER (câu hỏi) hoặc ASSISTANT (phản hồi). */
    @Column(name = "Role", nullable = false, length = 20)
    private String role;

    @Column(name = "Content", nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(name = "CriteriaJson", columnDefinition = "MEDIUMTEXT")
    private String criteriaJson;

    @Column(name = "ResultCount")
    private Integer resultCount;

    /** Ảnh chụp kết quả của lượt tìm để lịch sử có thể hiển thị đúng kết quả đã thấy. */
    @Column(name = "SnapshotJson", columnDefinition = "MEDIUMTEXT")
    private String snapshotJson;

    @Generated(event = EventType.INSERT)
    @Column(name = "CreatedAt", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;
}
