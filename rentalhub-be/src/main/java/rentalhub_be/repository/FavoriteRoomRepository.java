package rentalhub_be.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import rentalhub_be.entities.FavoriteRoom;

public interface FavoriteRoomRepository extends JpaRepository<FavoriteRoom, Long> {

    boolean existsByUser_IdAndRoom_Id(Long userId, Long roomId);

    Optional<FavoriteRoom> findByUser_IdAndRoom_Id(Long userId, Long roomId);

    @EntityGraph(attributePaths = { "room", "room.hostel" })
    Page<FavoriteRoom> findByUser_Id(Long userId, Pageable pageable);

    @Query("""
            SELECT favorite.room.id
            FROM FavoriteRoom favorite
            WHERE favorite.user.id = :userId
            ORDER BY favorite.createdAt DESC, favorite.id DESC
            """)
    List<Long> findRoomIdsByUserId(@Param("userId") Long userId);
}
