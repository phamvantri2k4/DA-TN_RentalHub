package rentalhub_be.repository;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import rentalhub_be.entities.ChatMessage;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

    /** Tin nhắn của một hội thoại, mới nhất trước; kèm sender để hiển thị tên. */
    @EntityGraph(attributePaths = { "sender" })
    Page<ChatMessage> findByConversation_IdOrderBySentAtDescIdDesc(
            Long conversationId, Pageable pageable);

    /** Tin nhắn cuối của hội thoại — dùng cho phần xem trước danh sách. */
    @EntityGraph(attributePaths = { "sender" })
    Optional<ChatMessage> findFirstByConversation_IdOrderBySentAtDescIdDesc(Long conversationId);

    /** Đếm tin chưa đọc của một phía: gửi bởi đối tác và sau mốc đã đọc của phía đó. */
    long countByConversation_IdAndSender_IdNotAndSentAtAfter(
            Long conversationId, Long senderId, java.time.LocalDateTime lastReadAt);

    /** Đếm mọi tin gửi bởi đối tác — dùng khi phía xem chưa từng đọc gì (LastReadAt null). */
    long countByConversation_IdAndSender_IdNot(Long conversationId, Long senderId);

    /**
     * Đếm tổng tin chưa đọc của một người trên mọi hội thoại họ tham gia:
     * tin do đối tác gửi và sau mốc đã đọc của phía đó (LastReadAt null coi như mốc 0).
     */
    @org.springframework.data.jpa.repository.Query("""
            SELECT COUNT(m) FROM ChatMessage m
            JOIN m.conversation c
            JOIN c.post p
            JOIN p.room r
            JOIN r.hostel h
            WHERE (h.owner.id = :userId OR c.renter.id = :userId)
              AND m.sender.id <> :userId
              AND (
                    CASE WHEN h.owner.id = :userId
                         THEN c.ownerLastReadAt
                         ELSE c.renterLastReadAt
                    END IS NULL
                    OR m.sentAt > (
                        CASE WHEN h.owner.id = :userId
                             THEN c.ownerLastReadAt
                             ELSE c.renterLastReadAt
                        END
                    )
                  )
            """)
    long countUnreadForUser(@org.springframework.data.repository.query.Param("userId") Long userId);
}
