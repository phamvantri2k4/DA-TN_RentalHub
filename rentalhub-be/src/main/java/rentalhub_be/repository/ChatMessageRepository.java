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
}
