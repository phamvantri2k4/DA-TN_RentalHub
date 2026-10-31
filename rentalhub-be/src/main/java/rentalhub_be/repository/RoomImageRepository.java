package rentalhub_be.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import rentalhub_be.entities.RoomImage;

public interface RoomImageRepository extends JpaRepository<RoomImage, Long> {

    List<RoomImage> findByRoom_IdOrderBySortOrderAscIdAsc(Long roomId);

    @Query("""
            SELECT ri FROM RoomImage ri
            WHERE ri.room.id IN :roomIds
            ORDER BY ri.room.id ASC, ri.sortOrder ASC, ri.id ASC
            """)
    List<RoomImage> findCoverCandidatesByRoomIds(@Param("roomIds") Collection<Long> roomIds);

    Optional<RoomImage> findByIdAndRoom_Id(Long id, Long roomId);

    long countByRoom_Id(Long roomId);

    @Query("SELECT MAX(ri.sortOrder) FROM RoomImage ri WHERE ri.room.id = :roomId")
    Integer findMaxSortOrderByRoomId(@Param("roomId") Long roomId);
}
