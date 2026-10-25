package rentalhub_be.repository;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import rentalhub_be.dto.hostels.HostelRoomCount;
import rentalhub_be.entities.Room;

public interface RoomRepository extends JpaRepository<Room, Long>, JpaSpecificationExecutor<Room> {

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
}
