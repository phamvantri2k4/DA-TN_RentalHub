package rentalhub_be.repository;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import rentalhub_be.entities.PostSearchDocument;

public interface PostSearchDocumentRepository extends JpaRepository<PostSearchDocument, Long> {

    List<PostSearchDocument> findBySyncStatusIn(Collection<String> statuses);

    @Query("""
            SELECT d FROM PostSearchDocument d
            WHERE d.syncStatus IN :statuses
              AND (d.embeddingModel <> :model OR d.dimensions <> :dimensions)
            """)
    List<PostSearchDocument> findOutdatedBySyncStatusIn(
            @Param("statuses") Collection<String> statuses,
            @Param("model") String model,
            @Param("dimensions") int dimensions);

    @Query("""
            SELECT d.id FROM PostSearchDocument d
            WHERE NOT EXISTS (SELECT p.id FROM Post p WHERE p.id = d.id)
            """)
    List<Long> findOrphanedPostIds();

    long countBySyncStatus(String syncStatus);

    /** Xoá tài liệu của phòng (khi xoá phòng/bài đăng) — idempotent. */
    void deleteByRoomId(Long roomId);

    /** Xoá tài liệu của mọi bài đăng thuộc hostel — dùng khi hostel bị xoá/ẩn. */
    @Modifying
    @Query("DELETE FROM PostSearchDocument d WHERE d.roomId IN (SELECT r.id FROM Room r WHERE r.hostel.id = :hostelId)")
    void deleteByHostelId(@Param("hostelId") Long hostelId);

    /** Đánh dấu INACTIVE mọi tài liệu của hostel (ẩn nhà trọ thì loại khỏi AI search). */
    @Modifying
    @Query("""
            UPDATE PostSearchDocument d
            SET d.syncStatus = 'INACTIVE', d.updatedAt = CURRENT_TIMESTAMP
            WHERE d.roomId IN (SELECT r.id FROM Room r WHERE r.hostel.id = :hostelId)
              AND d.syncStatus <> 'INACTIVE'
            """)
    int markInactiveByHostelId(@Param("hostelId") Long hostelId);

    /** Đánh dấu INACTIVE mọi tài liệu của phòng (ẩn tin/cho thuê thì loại khỏi AI search). */
    @Modifying
    @Query("""
            UPDATE PostSearchDocument d
            SET d.syncStatus = 'INACTIVE', d.updatedAt = CURRENT_TIMESTAMP
            WHERE d.roomId = :roomId AND d.syncStatus <> 'INACTIVE'
            """)
    int markInactiveByRoomId(@Param("roomId") Long roomId);
}
