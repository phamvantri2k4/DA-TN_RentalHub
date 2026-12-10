package rentalhub_be.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import rentalhub_be.entities.RentalContract;

public interface RentalContractRepository extends JpaRepository<RentalContract, Long> {

    /**
     * Chỉ đếm hợp đồng "hiện hành" (DRAFT/PENDING_SIGNATURE/ACTIVE) của yêu cầu.
     * Hợp đồng đã kết thúc (CANCELLED/COMPLETED/TERMINATED) không chặn tạo
     * hợp đồng mới cho cùng yêu cầu — giữ bản cũ làm lịch sử (xem V20).
     */
    @Query("""
            SELECT COUNT(c) > 0 FROM RentalContract c
            WHERE c.rentalRequest.id = :rentalRequestId
              AND c.status IN ('DRAFT', 'PENDING_SIGNATURE', 'ACTIVE')
            """)
    boolean existsCurrentByRentalRequest_Id(@Param("rentalRequestId") Long rentalRequestId);

    /**
     * Hợp đồng hiện hành của yêu cầu, nếu có. Ưu tiên hợp đồng đang hiệu lực,
     * fallback về bản nháp mới nhất; hợp đồng đã kết thúc không được trả về
     * khi bản hiện hành tồn tại.
     */
    Optional<RentalContract> findByRentalRequest_Id(Long rentalRequestId);

    /** Hợp đồng của một chủ trọ theo các trạng thái (mới nhất trước). */
    @EntityGraph(attributePaths = {"room", "room.hostel", "renter"})
    List<RentalContract> findByOwner_IdAndStatusInOrderByCreatedAtDescIdDesc(
            Long ownerId, Collection<String> statuses);

    Optional<RentalContract> findByRoom_IdAndStatus(Long roomId, String status);

    /** Toàn bộ hợp đồng của một người thuê (mọi trạng thái) — dùng cho đánh giá uy tín. */
    List<RentalContract> findByRenter_IdOrderByCreatedAtDescIdDesc(Long renterId);

    boolean existsByRenter_IdAndRoom_IdAndStatusIn(
            Long renterId, Long roomId, Collection<String> statuses);

    @EntityGraph(attributePaths = { "renter", "rentalRequest" })
    List<RentalContract> findByRoom_IdAndStatusInOrderByCreatedAtDescIdDesc(
            Long roomId, Collection<String> statuses);

    /** Hợp đồng ACTIVE của người thuê (phòng đang ở). */
    @EntityGraph(attributePaths = { "room.hostel", "owner", "renter", "rentalRequest" })
    List<RentalContract> findByRenter_IdAndStatus(Long renterId, String status);

    /** Hợp đồng ACTIVE của người thuê trên một phòng cụ thể. */
    Optional<RentalContract> findByRenter_IdAndRoom_IdAndStatus(
            Long renterId, Long roomId, String status);

    /** Toàn bộ hợp đồng theo trạng thái (dùng bởi job tự động hóa hóa đơn). */
    List<RentalContract> findByStatus(String status);

    /**
     * Lịch sử thuê (hợp đồng đã kết thúc) với bộ lọc tuỳ chọn: từ khoá (tên
     * người thuê / tên phòng / tên nhà trọ), trạng thái, khoảng thời gian theo
     * ngày bắt đầu, giới hạn theo phòng hoặc theo người thuê. Kết quả mới nhất
     * trước, phân trang. Pattern LIKE "%keyword%" đã được escape qua
     * PageRequestUtils.escapeLikePattern, ESCAPE '!' khớp với util đó.
     */
    @Query("""
            SELECT c FROM RentalContract c
            WHERE c.status IN :statuses
              AND (
                    :ownerId IS NOT NULL AND c.owner.id = :ownerId
                 OR :renterId IS NOT NULL AND c.renter.id = :renterId
              )
              AND (:roomId IS NULL OR c.room.id = :roomId)
              AND (:fromDate IS NULL OR c.startDate >= :fromDate)
              AND (:toDate IS NULL OR c.startDate < :toDate)
              AND (
                    :keyword IS NULL
                 OR LOWER(c.renter.fullName) LIKE LOWER(CONCAT('%', :keyword, '%')) ESCAPE '!'
                 OR LOWER(c.room.name) LIKE LOWER(CONCAT('%', :keyword, '%')) ESCAPE '!'
                 OR LOWER(c.room.hostel.name) LIKE LOWER(CONCAT('%', :keyword, '%')) ESCAPE '!'
              )
            """)
    Page<RentalContract> findEndedContracts(
            @Param("ownerId") Long ownerId,
            @Param("renterId") Long renterId,
            @Param("statuses") Collection<String> statuses,
            @Param("keyword") String keyword,
            @Param("fromDate") LocalDateTime fromDate,
            @Param("toDate") LocalDateTime toDate,
            @Param("roomId") Long roomId,
            Pageable pageable);

    long countByStatus(String status);

    long countByOwner_IdAndStatus(Long ownerId, String status);

    /** Số hợp đồng được tạo trong kỳ (ownerId = null: toàn hệ thống). */
    @Query("""
            SELECT COUNT(c) FROM RentalContract c
            WHERE (:ownerId IS NULL OR c.owner.id = :ownerId)
              AND c.createdAt >= :from AND c.createdAt < :to
            """)
    long countCreatedInRange(
            @Param("ownerId") Long ownerId,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to);
}
