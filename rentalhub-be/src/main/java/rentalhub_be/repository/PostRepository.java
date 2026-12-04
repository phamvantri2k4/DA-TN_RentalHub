package rentalhub_be.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import rentalhub_be.entities.Post;

public interface PostRepository extends JpaRepository<Post, Long>, JpaSpecificationExecutor<Post> {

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

    /** Tin đăng của các phòng, mới nhất trước — dùng cho màn quản lý theo phòng. */
    @EntityGraph(attributePaths = {"room"})
    List<Post> findByRoom_IdInOrderByCreatedAtDescIdDesc(Collection<Long> roomIds);

    @EntityGraph(attributePaths = {"room", "room.hostel"})
    Page<Post> findByRoom_Hostel_Owner_Id(Long ownerId, Pageable pageable);

    /** Post + đầy đủ quan hệ (room, hostel, owner) cho kiểm tra quyền chat. */
    @EntityGraph(attributePaths = {"room", "room.hostel", "room.hostel.owner"})
    Optional<Post> findWithRelationsById(Long id);

    long countByStatus(String status);

    long countByRoom_Hostel_Owner_Id(Long ownerId);

    long countByRoom_Hostel_Owner_IdAndStatus(Long ownerId, String status);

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

    @EntityGraph(attributePaths = {"room", "room.hostel", "room.hostel.owner"})
    @Query("""
            SELECT p FROM Post p
            WHERE (:ownerId IS NULL OR p.room.hostel.owner.id = :ownerId)
              AND (:hostelId IS NULL OR p.room.hostel.id = :hostelId)
              AND (:status IS NULL OR p.status = :status)
              AND (:keyword IS NULL OR :keyword = ''
                   OR LOWER(p.title) LIKE LOWER(CONCAT('%', :keyword, '%')) ESCAPE '!'
                   OR LOWER(p.room.name) LIKE LOWER(CONCAT('%', :keyword, '%')) ESCAPE '!'
                   OR LOWER(p.room.hostel.name) LIKE LOWER(CONCAT('%', :keyword, '%')) ESCAPE '!'
                   OR LOWER(p.room.hostel.owner.fullName) LIKE LOWER(CONCAT('%', :keyword, '%')) ESCAPE '!')
            """)
    Page<Post> searchForAdmin(
            @Param("ownerId") Long ownerId,
            @Param("hostelId") Long hostelId,
            @Param("status") String status,
            @Param("keyword") String keyword,
            Pageable pageable);

    /** Id các bài đăng theo trạng thái — dùng cho reindex AI Search. */
    @Query("SELECT p.id FROM Post p WHERE p.status = :status")
    List<Long> findIdsByStatus(@Param("status") String status);

    /** Id các bài đăng thuộc một phòng — đồng bộ chỉ mục AI khi phòng đổi. */
    @Query("SELECT p.id FROM Post p WHERE p.room.id = :roomId")
    List<Long> findIdsByRoomId(@Param("roomId") Long roomId);

    /** Id các bài đăng thuộc một nhà trọ — đồng bộ chỉ mục AI khi nhà trọ đổi. */
    @Query("SELECT p.id FROM Post p WHERE p.room.hostel.id = :hostelId")
    List<Long> findIdsByHostelId(@Param("hostelId") Long hostelId);
}
