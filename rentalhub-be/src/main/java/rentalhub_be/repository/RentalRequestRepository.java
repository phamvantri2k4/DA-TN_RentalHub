package rentalhub_be.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import rentalhub_be.entities.RentalRequest;

public interface RentalRequestRepository extends JpaRepository<RentalRequest, Long> {

    boolean existsByRenter_IdAndRoom_IdAndRequestTypeAndStatusIn(
            Long renterId, Long roomId, String requestType, Collection<String> statuses);

    List<RentalRequest> findByRoom_IdAndStatusAndIdNot(Long roomId, String status, Long id);

    @EntityGraph(attributePaths = { "renter" })
    Optional<RentalRequest> findFirstByRoom_IdAndStatusOrderByUpdatedAtDescIdDesc(
            Long roomId, String status);

    @EntityGraph(attributePaths = { "room", "room.hostel", "renter" })
    Page<RentalRequest> findByRenter_Id(Long renterId, Pageable pageable);

    @EntityGraph(attributePaths = { "room", "room.hostel", "renter" })
    Page<RentalRequest> findByRenter_IdAndStatus(Long renterId, String status, Pageable pageable);

    @EntityGraph(attributePaths = { "room", "room.hostel", "renter" })
    Page<RentalRequest> findByRoom_Hostel_Owner_Id(Long ownerId, Pageable pageable);

    @EntityGraph(attributePaths = { "room", "room.hostel", "renter" })
    Page<RentalRequest> findByRoom_Hostel_Owner_IdAndStatus(
            Long ownerId, String status, Pageable pageable);

    @EntityGraph(attributePaths = { "room", "room.hostel", "renter" })
    Page<RentalRequest> findByRoom_Id(Long roomId, Pageable pageable);

    @EntityGraph(attributePaths = { "room", "room.hostel", "renter" })
    Page<RentalRequest> findByRoom_IdAndStatus(Long roomId, String status, Pageable pageable);

    @EntityGraph(attributePaths = { "room", "room.hostel", "renter" })
    Page<RentalRequest> findByRenter_IdAndRoom_Id(Long renterId, Long roomId, Pageable pageable);

    @EntityGraph(attributePaths = { "room", "room.hostel", "renter" })
    Page<RentalRequest> findByRenter_IdAndRoom_IdAndStatus(
            Long renterId, Long roomId, String status, Pageable pageable);

    /** Số yêu cầu thuê đang chờ xử lý trên toàn hệ thống (dashboard admin). */
    long countByStatus(String status);

    /** Số yêu cầu thuê đang chờ xử lý của một chủ trọ (dashboard owner). */
    long countByRoom_Hostel_Owner_IdAndStatus(Long ownerId, String status);

    /** Số yêu cầu chờ xử lý CHƯA ĐỌC của một chủ trọ (badge thông báo). */
    long countByRoom_Hostel_Owner_IdAndStatusAndReadFalse(Long ownerId, String status);

    /** Đánh dấu mọi yêu cầu chưa đọc của một chủ trọ là đã đọc; trả về số bản ghi đã đổi. */
    @Modifying
    @Query("""
            UPDATE RentalRequest r SET r.read = true
            WHERE r.room.hostel.owner.id = :ownerId AND r.read = false
            """)
    int markAllReadByOwnerId(@Param("ownerId") Long ownerId);
}
