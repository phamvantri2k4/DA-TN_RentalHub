package rentalhub_be.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import rentalhub_be.entities.RoomImage;

public interface RoomImageRepository extends JpaRepository<RoomImage, Long> {

    List<RoomImage> findByRoom_IdOrderBySortOrderAscIdAsc(Long roomId);

    Optional<RoomImage> findByIdAndRoom_Id(Long id, Long roomId);

    long countByRoom_Id(Long roomId);

    @Query("SELECT MAX(ri.sortOrder) FROM RoomImage ri WHERE ri.room.id = :roomId")
    Integer findMaxSortOrderByRoomId(@Param("roomId") Long roomId);
}
