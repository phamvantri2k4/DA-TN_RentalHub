package rentalhub_be.repository;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import rentalhub_be.entities.AiSearchConversation;

public interface AiSearchConversationRepository extends JpaRepository<AiSearchConversation, Long> {

    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("DELETE FROM AiSearchConversation c WHERE c.user.id = :userId")
    int deleteAllByUserId(@Param("userId") Long userId);

    Optional<AiSearchConversation> findFirstByUser_IdOrderByIdDesc(Long userId);

    @Query(value = "SELECT * FROM AiSearchConversations WHERE UserId = :userId ORDER BY Id DESC LIMIT 1 FOR UPDATE",
            nativeQuery = true)
    Optional<AiSearchConversation> findLatestForUpdateByUserId(@Param("userId") Long userId);

    @Query(value = """
            SELECT c.Id AS id, firstMessage.Content AS title, lastMessage.Content AS preview,
                   lastMessage.CreatedAt AS updatedAt,
                   (SELECT COUNT(*) FROM AiSearchMessages counted WHERE counted.ConversationId = c.Id) AS messageCount
            FROM AiSearchConversations c
            JOIN AiSearchMessages lastMessage
              ON lastMessage.Id = (SELECT MAX(latest.Id) FROM AiSearchMessages latest WHERE latest.ConversationId = c.Id)
            JOIN AiSearchMessages firstMessage
              ON firstMessage.Id = (SELECT MIN(firstUser.Id) FROM AiSearchMessages firstUser
                                    WHERE firstUser.ConversationId = c.Id AND firstUser.Role = 'USER')
            WHERE c.UserId = :userId
            ORDER BY lastMessage.Id DESC
            """, countQuery = """
            SELECT COUNT(*) FROM AiSearchConversations c
            WHERE c.UserId = :userId
              AND EXISTS (SELECT 1 FROM AiSearchMessages message WHERE message.ConversationId = c.Id)
            """, nativeQuery = true)
    Page<AiSearchConversationSummaryProjection> findConversationSummaries(
            @Param("userId") Long userId, Pageable pageable);
}
