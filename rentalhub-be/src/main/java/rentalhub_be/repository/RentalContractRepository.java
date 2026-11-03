package rentalhub_be.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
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

    Optional<RentalContract> findByRoom_IdAndStatus(Long roomId, String status);

    boolean existsByRenter_IdAndRoom_IdAndStatusIn(
            Long renterId, Long roomId, Collection<String> statuses);

    @EntityGraph(attributePaths = { "renter", "rentalRequest" })
    List<RentalContract> findByRoom_IdAndStatusInOrderByCreatedAtDescIdDesc(
            Long roomId, Collection<String> statuses);
}
