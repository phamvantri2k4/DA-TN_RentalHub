package rentalhub_be.repository;

import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import rentalhub_be.dto.hostels.HostelRoomCount;
import rentalhub_be.entities.Room;

public interface RoomRepository extends JpaRepository<Room, Long>, JpaSpecificationExecutor<Room> {

    /**
     * Phòng thuộc sở hữu của một chủ trọ cho màn quản lý tin đăng theo phòng,
     * kèm lọc theo từ khoá (tên phòng/nhà trọ/tiêu đề tin) và trạng thái tin
     * ({@code NONE} = phòng chưa có tin đăng đang hoạt động).
     */
    @EntityGraph(attributePaths = {"hostel"})
    @Query("""
            SELECT r FROM Room r
            WHERE r.hostel.owner.id = :ownerId
              AND (:keyword = ''
                   OR LOWER(r.name) LIKE LOWER(CONCAT('%', :keyword, '%')) ESCAPE '!'
                   OR LOWER(r.hostel.name) LIKE LOWER(CONCAT('%', :keyword, '%')) ESCAPE '!'
                   OR EXISTS (SELECT tp.id FROM Post tp
                              WHERE tp.room = r
                                AND LOWER(tp.title) LIKE LOWER(CONCAT('%', :keyword, '%')) ESCAPE '!'))
              AND (:status = ''
                   OR (:status = 'NONE' AND NOT EXISTS (
                           SELECT ap.id FROM Post ap
                           WHERE ap.room = r AND ap.status IN :activeStatuses))
                   OR EXISTS (SELECT sp.id FROM Post sp
                              WHERE sp.room = r AND sp.status = :status))
            """)
    Page<Room> findOwnerRoomsForListingManagement(
            @Param("ownerId") Long ownerId,
            @Param("keyword") String keyword,
            @Param("status") String status,
            @Param("activeStatuses") Collection<String> activeStatuses,
            Pageable pageable);

    boolean existsByHostel_IdAndName(Long hostelId, String name);

    boolean existsByHostel_IdAndNameAndIdNot(Long hostelId, String name, Long id);

    List<Room> findByHostel_IdOrderByCreatedAtAscIdAsc(Long hostelId);

    long countByHostel_Id(Long hostelId);

    @Query("""
            SELECT new rentalhub_be.dto.hostels.HostelRoomCount(r.hostel.id, COUNT(r))
            FROM Room r
            WHERE r.hostel.id IN :hostelIds
            GROUP BY r.hostel.id
            """)
    List<HostelRoomCount> countGroupedByHostelIds(@Param("hostelIds") Collection<Long> hostelIds);

    @Query(value = """
            SELECT COUNT(*)
            FROM `RentalContracts`
            WHERE `RoomId` = :roomId AND `Status` = 'ACTIVE'
            """, nativeQuery = true)
    long countActiveContractsByRoomId(@Param("roomId") Long roomId);

    long countByStatus(String status);

    long countByHostel_Owner_Id(Long ownerId);

    long countByHostel_Owner_IdAndStatus(Long ownerId, String status);
}
