package rentalhub_be.repository;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import rentalhub_be.entities.RoomAmenity;

public interface RoomAmenityRepository extends JpaRepository<RoomAmenity, RoomAmenity.RoomAmenityId> {

    /** Mã phòng có đủ TẤT CẢ tiện ích yêu cầu (AND) — dùng lọc tiện ích bắt buộc. */
    @Query("""
            SELECT ra.roomId FROM RoomAmenity ra
            WHERE ra.roomId IN :roomIds AND ra.amenityId IN :amenityIds
            GROUP BY ra.roomId
            HAVING COUNT(DISTINCT ra.amenityId) = :amenityCount
            """)
    List<Long> findRoomIdsHavingAllAmenities(
            @Param("roomIds") Collection<Long> roomIds,
            @Param("amenityIds") Collection<Long> amenityIds,
            @Param("amenityCount") long amenityCount);

    @Query("SELECT DISTINCT ra.roomId FROM RoomAmenity ra WHERE ra.amenityId IN :amenityIds")
    List<Long> findRoomIdsHavingAnyAmenity(@Param("amenityIds") Collection<Long> amenityIds);

    /** Mã phòng có đủ TẤT CẢ tiện ích yêu cầu (không giới hạn danh sách phòng đầu vào). */
    @Query("""
            SELECT ra.roomId FROM RoomAmenity ra
            WHERE ra.amenityId IN :amenityIds
            GROUP BY ra.roomId
            HAVING COUNT(DISTINCT ra.amenityId) = :amenityCount
            """)
    List<Long> findRoomIdsHavingAllAmenities(
            @Param("amenityIds") Collection<Long> amenityIds,
            @Param("amenityCount") long amenityCount);

    List<RoomAmenity> findByRoomId(Long roomId);

    List<RoomAmenity> findByRoomIdIn(Collection<Long> roomIds);

    /** Xoá toàn bộ tiện ích của một phòng (dùng khi thay thế tập tiện ích). */
    void deleteByRoomId(Long roomId);
}
