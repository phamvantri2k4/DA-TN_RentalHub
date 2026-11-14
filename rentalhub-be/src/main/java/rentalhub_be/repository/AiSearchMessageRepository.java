package rentalhub_be.repository;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import rentalhub_be.entities.AiSearchMessage;

public interface AiSearchMessageRepository extends JpaRepository<AiSearchMessage, Long> {

    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query(value = "DELETE m FROM AiSearchMessages m "
            + "JOIN AiSearchConversations c ON c.Id = m.ConversationId WHERE c.UserId = :userId",
            nativeQuery = true)
    int deleteAllByUserId(@org.springframework.data.repository.query.Param("userId") Long userId);

    List<AiSearchMessage> findByConversation_IdOrderByCreatedAtAscIdAsc(Long conversationId);

    List<AiSearchMessage> findTop8ByConversation_IdOrderByIdDesc(Long conversationId);

    /** N lượt gần nhất của hội thoại theo thứ tự thời gian để ghép ngữ cảnh. */
    List<AiSearchMessage> findTop10ByConversation_IdAndRoleInOrderByIdDesc(
            Long conversationId, Collection<String> roles);

    long countByConversation_Id(Long conversationId);
}
