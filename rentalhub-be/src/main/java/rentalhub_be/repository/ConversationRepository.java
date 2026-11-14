package rentalhub_be.repository;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import rentalhub_be.entities.Conversation;

public interface ConversationRepository extends JpaRepository<Conversation, Long> {

    /** Tìm hội thoại của một cặp chủ trọ + người thuê (duy nhất theo ràng buộc UQ). */
    @EntityGraph(attributePaths = { "post", "post.room", "post.room.hostel", "owner", "renter" })
    Optional<Conversation> findByOwner_IdAndRenter_Id(Long ownerId, Long renterId);

    /**
     * Chèn hội thoại nếu cặp (OwnerId, RenterId) chưa tồn tại. Dùng
     * {@code INSERT IGNORE} + unique constraint để hai request đồng thời
     * không tạo trùng; request thua cuộc sẽ đọc lại hội thoại đã có.
     */
    @Modifying
    @Query(value = """
            INSERT IGNORE INTO `ChatConversations`
                (`PostId`, `RenterId`, `OwnerId`, `CreatedAt`, `UpdatedAt`)
            VALUES (:postId, :renterId, :ownerId, CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6))
            """, nativeQuery = true)
    int insertIfAbsent(@Param("postId") Long postId,
            @Param("renterId") Long renterId,
            @Param("ownerId") Long ownerId);

    /** Cập nhật ngữ cảnh tin đăng đang mở mà không làm đổi thời gian hoạt động cuối. */
    @Modifying
    @Query(value = """
            UPDATE `ChatConversations`
            SET `PostId` = :postId
            WHERE `Id` = :conversationId
            """, nativeQuery = true)
    int updatePostContext(@Param("conversationId") Long conversationId,
            @Param("postId") Long postId);

    /**
     * Danh sách hội thoại của một người — owner hoặc renter, mới hoạt động
     * trước; kèm post + room + hostel + hai phía để hiển thị.
     */
    @EntityGraph(attributePaths = { "post", "post.room", "post.room.hostel", "owner", "renter" })
    Page<Conversation> findByOwner_IdOrRenter_IdOrderByUpdatedAtDescIdDesc(
            Long ownerId, Long renterId, Pageable pageable);

    /**
     * Hội thoại + đầy đủ quan hệ để kiểm tra quyền truy cập (sender phải là
     * renter hoặc owner của hội thoại).
     */
    @EntityGraph(attributePaths = { "post", "post.room", "post.room.hostel", "owner", "renter" })
    Optional<Conversation> findWithRelationsById(Long id);
}
