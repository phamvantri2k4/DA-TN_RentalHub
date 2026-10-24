package rentalhub_be.repository;

import java.util.Collection;
import java.util.List;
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
}
