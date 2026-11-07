package rentalhub_be.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import rentalhub_be.entities.Post;

public interface PostRepository extends JpaRepository<Post, Long> {

    boolean existsByRoom_IdAndStatusIn(Long roomId, Collection<String> statuses);

    @Query("""
            SELECT DISTINCT p.room.id
            FROM Post p
            WHERE p.room.hostel.id = :hostelId
              AND p.status IN :statuses
            """)
    List<Long> findRoomIdsByHostelIdAndStatusIn(@Param("hostelId") Long hostelId,
            @Param("statuses") Collection<String> statuses);

    Optional<Post> findFirstByRoom_IdAndStatusInOrderByCreatedAtDescIdDesc(Long roomId,
            Collection<String> statuses);

    @EntityGraph(attributePaths = {"room", "room.hostel"})
    Page<Post> findByRoom_Hostel_Owner_Id(Long ownerId, Pageable pageable);

    /** Post + đầy đủ quan hệ (room, hostel, owner) cho kiểm tra quyền chat. */
    @EntityGraph(attributePaths = {"room", "room.hostel", "room.hostel.owner"})
    Optional<Post> findWithRelationsById(Long id);

    @EntityGraph(attributePaths = {"room", "room.hostel"})
    @Query("""
            SELECT p FROM Post p
            WHERE p.status = :postStatus
              AND p.room.status = :roomStatus
              AND p.room.hostel.status = :hostelStatus
            """)
    Page<Post> findPublishedFeed(
            @Param("postStatus") String postStatus,
            @Param("roomStatus") String roomStatus,
            @Param("hostelStatus") String hostelStatus,
            Pageable pageable);

    @EntityGraph(attributePaths = {"room", "room.hostel"})
    @Query("""
            SELECT p FROM Post p
            WHERE p.room.hostel.owner.id = :ownerId
              AND (LOWER(p.title) LIKE LOWER(CONCAT('%', :keyword, '%')) ESCAPE '!'
                   OR LOWER(p.room.name) LIKE LOWER(CONCAT('%', :keyword, '%')) ESCAPE '!'
                   OR LOWER(p.room.hostel.name) LIKE LOWER(CONCAT('%', :keyword, '%')) ESCAPE '!')
            """)
    Page<Post> searchByOwner(
            @Param("ownerId") Long ownerId,
            @Param("keyword") String keyword,
            Pageable pageable);
}
