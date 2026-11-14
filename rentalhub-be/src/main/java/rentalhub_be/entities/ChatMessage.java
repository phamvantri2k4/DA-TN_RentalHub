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
 * Một tin nhắn trong hội thoại chat — bảng `ChatMessages` có sẵn từ V1.
 * Trigger DB {@code TR_ChatMessages_RequireParticipant_Insert} chặn gửi tin
 * khi sender không phải renter hoặc owner của tin đăng.
 */
@Entity
@Table(name = "ChatMessages")
@Getter
@Setter
@NoArgsConstructor
public class ChatMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "Id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ConversationId", nullable = false)
    private Conversation conversation;

    /** Tin đăng mà tin nhắn này đang trao đổi — giữ ngữ cảnh riêng từng tin. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "PostId")
    private Post post;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "SenderId", nullable = false)
    private User sender;

    @Column(name = "Content", nullable = false, columnDefinition = "TEXT")
    private String content;

    @Generated(event = EventType.INSERT)
    @Column(name = "SentAt", nullable = false, insertable = false, updatable = false)
    private LocalDateTime sentAt;
}
