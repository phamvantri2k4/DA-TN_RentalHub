package rentalhub_be.repository;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import rentalhub_be.entities.Conversation;

public interface ConversationRepository extends JpaRepository<Conversation, Long> {

    /** Tìm hội thoại của một cặp tin đăng + người thuê (duy nhất theo ràng buộc UQ). */
    Optional<Conversation> findByPost_IdAndRenter_Id(Long postId, Long renterId);

    /**
     * Danh sách hội thoại của một người (owner hoặc renter của tin đăng),
     * mới hoạt động trước; kèm post + room + hostel + renter để hiển thị.
     */
    @EntityGraph(attributePaths = { "post", "post.room", "post.room.hostel", "renter" })
    Page<Conversation> findByPost_Room_Hostel_Owner_IdOrderByUpdatedAtDescIdDesc(
            Long ownerId, Pageable pageable);

    @EntityGraph(attributePaths = { "post", "post.room", "post.room.hostel", "renter" })
    Page<Conversation> findByRenter_IdOrderByUpdatedAtDescIdDesc(Long renterId, Pageable pageable);

    /**
     * Hội thoại + đầy đủ quan hệ để kiểm tra quyền truy cập (sender phải là
     * renter hoặc owner của tin đăng).
     */
    @EntityGraph(attributePaths = { "post", "post.room", "post.room.hostel", "renter" })
    Optional<Conversation> findWithRelationsById(Long id);
}
