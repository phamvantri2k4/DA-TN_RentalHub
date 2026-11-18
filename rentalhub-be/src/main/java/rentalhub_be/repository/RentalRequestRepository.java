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
    @Query("""
            SELECT r FROM RentalRequest r
            WHERE (:ownerId IS NULL OR r.room.hostel.owner.id = :ownerId)
              AND (:renterId IS NULL OR r.renter.id = :renterId)
              AND (:roomId IS NULL OR r.room.id = :roomId)
              AND (:status IS NULL OR r.status = :status)
              AND (:requestType IS NULL OR r.requestType = :requestType)
            """)
    Page<RentalRequest> search(
            @Param("ownerId") Long ownerId,
            @Param("renterId") Long renterId,
            @Param("roomId") Long roomId,
            @Param("status") String status,
            @Param("requestType") String requestType,
            Pageable pageable);

    /** Đếm yêu cầu theo cùng bộ lọc như {@link #search}, dùng cho tab phân loại. */
    @Query("""
            SELECT COUNT(r) FROM RentalRequest r
            WHERE (:ownerId IS NULL OR r.room.hostel.owner.id = :ownerId)
              AND (:renterId IS NULL OR r.renter.id = :renterId)
              AND (:roomId IS NULL OR r.room.id = :roomId)
              AND (:status IS NULL OR r.status = :status)
              AND (:requestType IS NULL OR r.requestType = :requestType)
            """)
    long countSearch(
            @Param("ownerId") Long ownerId,
            @Param("renterId") Long renterId,
            @Param("roomId") Long roomId,
            @Param("status") String status,
            @Param("requestType") String requestType);

    /** Số yêu cầu thuê đang chờ xử lý trên toàn hệ thống (dashboard admin). */
    long countByStatus(String status);

    /** Số yêu cầu thuê đang chờ xử lý của một chủ trọ (dashboard owner). */
    long countByRoom_Hostel_Owner_IdAndStatus(Long ownerId, String status);

    /** Số yêu cầu chờ xử lý CHƯA ĐỌC của một chủ trọ (badge thông báo). */
    long countByRoom_Hostel_Owner_IdAndStatusAndReadFalse(Long ownerId, String status);

    /** Số yêu cầu PENDING người thuê đã gửi (badge điều hướng). */
    long countByRenter_IdAndStatus(Long renterId, String status);

    /** Số yêu cầu PENDING theo loại của một người thuê. */
    long countByRenter_IdAndStatusAndRequestType(
            Long renterId, String status, String requestType);

    /** Số yêu cầu PENDING theo loại trên các phòng của một chủ trọ. */
    long countByRoom_Hostel_Owner_IdAndStatusAndRequestType(
            Long ownerId, String status, String requestType);

    /** Đánh dấu mọi yêu cầu chưa đọc của một chủ trọ là đã đọc; trả về số bản ghi đã đổi. */
    @Modifying
    @Query("""
            UPDATE RentalRequest r SET r.read = true
            WHERE r.room.hostel.owner.id = :ownerId AND r.read = false
            """)
    int markAllReadByOwnerId(@Param("ownerId") Long ownerId);

    /** Số yêu cầu được gửi trong kỳ (ownerId = null: toàn hệ thống). */
    @Query("""
            SELECT COUNT(r) FROM RentalRequest r
            WHERE (:ownerId IS NULL OR r.room.hostel.owner.id = :ownerId)
              AND r.sentAt >= :from AND r.sentAt < :to
            """)
    long countSentInRange(
            @Param("ownerId") Long ownerId,
            @Param("from") java.time.LocalDateTime from,
            @Param("to") java.time.LocalDateTime to);
}
