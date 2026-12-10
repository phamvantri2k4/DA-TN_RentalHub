package rentalhub_be.repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import rentalhub_be.entities.Invoice;

public interface InvoiceRepository extends JpaRepository<Invoice, Long> {

    boolean existsByRentalContract_IdAndBillingYearAndBillingMonth(
            Long contractId, Integer billingYear, Integer billingMonth);

    /**
     * Khóa hàng hóa đơn (PESSIMISTIC_WRITE) để ghi nhận thanh toán tuần tự:
     * hai request đồng thời cho cùng hóa đơn sẽ xếp hàng, bản sau đọc lại số
     * nợ còn lại sau khi bản trước đã commit.
     */
    @Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM Invoice i WHERE i.id = :invoiceId")
    Optional<Invoice> findByIdForUpdate(@Param("invoiceId") Long invoiceId);

    Optional<Invoice> findByRentalContract_IdAndBillingYearAndBillingMonth(
            Long contractId, Integer billingYear, Integer billingMonth);

    /** Hóa đơn của chủ trọ trong một kỳ — dựng bảng thu tiền theo phòng. */
    @EntityGraph(attributePaths = {
            "rentalContract", "rentalContract.room", "rentalContract.room.hostel",
            "rentalContract.renter"
    })
    List<Invoice> findByRentalContract_Owner_IdAndBillingYearAndBillingMonth(
            Long ownerId, Integer billingYear, Integer billingMonth);

    /** Danh sách hóa đơn của chủ trọ (lọc theo trạng thái nếu có), mới nhất trước. */
    @EntityGraph(attributePaths = {
            "rentalContract", "rentalContract.room", "rentalContract.room.hostel",
            "rentalContract.renter"
    })
    Page<Invoice> findByRentalContract_Owner_Id(Long ownerId, Pageable pageable);

    @EntityGraph(attributePaths = {
            "rentalContract", "rentalContract.room", "rentalContract.room.hostel",
            "rentalContract.renter"
    })
    Page<Invoice> findByRentalContract_Owner_IdAndStatus(
            Long ownerId, String status, Pageable pageable);

    /** Danh sách hóa đơn của người thuê (lọc theo trạng thái nếu có), mới nhất trước. */
    @EntityGraph(attributePaths = {
            "rentalContract", "rentalContract.room", "rentalContract.room.hostel",
            "rentalContract.renter"
    })
    Page<Invoice> findByRentalContract_Renter_Id(Long renterId, Pageable pageable);

    @EntityGraph(attributePaths = {
            "rentalContract", "rentalContract.room", "rentalContract.room.hostel",
            "rentalContract.renter"
    })
    Page<Invoice> findByRentalContract_Renter_IdAndStatus(
            Long renterId, String status, Pageable pageable);

    /** Hóa đơn của một phòng theo vai trò — luôn AND với owner/renter id. */
    @EntityGraph(attributePaths = {
            "rentalContract", "rentalContract.room", "rentalContract.room.hostel",
            "rentalContract.renter"
    })
    Page<Invoice> findByRentalContract_Room_Id(Long roomId, Pageable pageable);

    @EntityGraph(attributePaths = {
            "rentalContract", "rentalContract.room", "rentalContract.room.hostel",
            "rentalContract.renter"
    })
    Page<Invoice> findByRentalContract_Room_IdAndStatus(
            Long roomId, String status, Pageable pageable);

    @EntityGraph(attributePaths = {
            "rentalContract", "rentalContract.room", "rentalContract.room.hostel",
            "rentalContract.renter"
    })
    Page<Invoice> findByRentalContract_Renter_IdAndRentalContract_Room_Id(
            Long renterId, Long roomId, Pageable pageable);

    @EntityGraph(attributePaths = {
            "rentalContract", "rentalContract.room", "rentalContract.room.hostel",
            "rentalContract.renter"
    })
    Page<Invoice> findByRentalContract_Renter_IdAndRentalContract_Room_IdAndStatus(
            Long renterId, Long roomId, String status, Pageable pageable);

    /**
     * Hóa đơn chờ điện nước của một phòng/kỳ (phòng qua hợp đồng). Dùng khi
     * lưu điện nước/xác nhận không phát sinh để tìm hóa đơn cần phát hành.
     */
    Optional<Invoice> findByRentalContract_Room_IdAndBillingYearAndBillingMonth(
            Long roomId, Integer billingYear, Integer billingMonth);

    /** Hóa đơn còn PENDING_UTILITY của hợp đồng — quét resolve khi hợp đồng kết thúc. */
    java.util.List<Invoice> findByStatus(String status);

    Optional<Invoice> findByStatusAndRentalContract_IdAndBillingYearAndBillingMonth(
            String status, Long contractId, Integer billingYear, Integer billingMonth);

    /** Hóa đơn UNPAID đã quá hạn — job hằng ngày chuyển sang OVERDUE. */
    java.util.List<Invoice> findByStatusAndDueDateBefore(String status, java.time.LocalDateTime before);

    /** Hóa đơn quá hạn của mọi hợp đồng thuộc chủ trọ — tính tổng nợ theo phòng. */
    @EntityGraph(attributePaths = {
            "rentalContract", "rentalContract.room", "rentalContract.room.hostel",
            "rentalContract.renter"
    })
    java.util.List<Invoice> findByRentalContract_Owner_IdAndStatus(Long ownerId, String status);

    @EntityGraph(attributePaths = {
            "rentalContract", "rentalContract.room", "rentalContract.room.hostel",
            "rentalContract.renter", "rentalContract.owner"
    })
    @Query("SELECT i FROM Invoice i WHERE i.id = :id")
    Optional<Invoice> findWithContractById(@Param("id") Long id);

    long countByStatus(String status);

    long countByRentalContract_Owner_IdAndStatus(Long ownerId, String status);

    /* ==================== Báo cáo theo kỳ (dashboard) ====================
     * ownerId = null nghĩa là toàn hệ thống (dashboard admin); có giá trị thì
     * chỉ tính hóa đơn thuộc chủ trọ đó. Ngày giờ dùng khoảng nửa mở [from, to).
     */

    /** Tổng tiền hóa đơn ở một trạng thái, tính theo thời điểm thanh toán (paidAt). */
    @Query("""
            SELECT COALESCE(SUM(i.totalAmount), 0) FROM Invoice i
            WHERE (:ownerId IS NULL OR i.rentalContract.owner.id = :ownerId)
              AND i.status = :status
              AND i.paidAt >= :from AND i.paidAt < :to
            """)
    BigDecimal sumPaidAmountInRange(
            @Param("ownerId") Long ownerId,
            @Param("status") String status,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to);

    /** Tổng tiền hóa đơn phát sinh trong kỳ (theo ngày phát hành, fallback ngày tạo). */
    @Query("""
            SELECT COALESCE(SUM(i.totalAmount), 0) FROM Invoice i
            WHERE (:ownerId IS NULL OR i.rentalContract.owner.id = :ownerId)
              AND COALESCE(i.issuedAt, i.createdAt) >= :from
              AND COALESCE(i.issuedAt, i.createdAt) < :to
            """)
    BigDecimal sumIssuedAmountInRange(
            @Param("ownerId") Long ownerId,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to);

    /** Tổng công nợ của các hóa đơn phát sinh trong kỳ (chưa trả hoặc quá hạn). */
    @Query("""
            SELECT COALESCE(SUM(i.totalAmount), 0) FROM Invoice i
            WHERE (:ownerId IS NULL OR i.rentalContract.owner.id = :ownerId)
              AND i.status IN ('UNPAID', 'OVERDUE')
              AND COALESCE(i.issuedAt, i.createdAt) >= :from
              AND COALESCE(i.issuedAt, i.createdAt) < :to
            """)
    BigDecimal sumOutstandingIssuedInRange(
            @Param("ownerId") Long ownerId,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to);

    /** Số hóa đơn phát sinh trong kỳ theo trạng thái. */
    @Query("""
            SELECT COUNT(i) FROM Invoice i
            WHERE (:ownerId IS NULL OR i.rentalContract.owner.id = :ownerId)
              AND i.status = :status
              AND COALESCE(i.issuedAt, i.createdAt) >= :from
              AND COALESCE(i.issuedAt, i.createdAt) < :to
            """)
    long countIssuedInRangeByStatus(
            @Param("ownerId") Long ownerId,
            @Param("status") String status,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to);

    /** Tiền hóa đơn đã trả, gộp theo năm/tháng thanh toán — dựng biểu đồ 12 tháng. */
    @Query("""
            SELECT YEAR(i.paidAt), MONTH(i.paidAt), COALESCE(SUM(i.totalAmount), 0)
            FROM Invoice i
            WHERE (:ownerId IS NULL OR i.rentalContract.owner.id = :ownerId)
              AND i.status = 'PAID'
              AND i.paidAt >= :from AND i.paidAt < :to
            GROUP BY YEAR(i.paidAt), MONTH(i.paidAt)
            """)
    List<Object[]> monthlyPaidAmountInRange(
            @Param("ownerId") Long ownerId,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to);

    /** Tiền hóa đơn phát sinh, gộp theo năm/tháng phát hành — dựng biểu đồ 12 tháng. */
    @Query("""
            SELECT YEAR(COALESCE(i.issuedAt, i.createdAt)),
                   MONTH(COALESCE(i.issuedAt, i.createdAt)),
                   COALESCE(SUM(i.totalAmount), 0)
            FROM Invoice i
            WHERE (:ownerId IS NULL OR i.rentalContract.owner.id = :ownerId)
              AND COALESCE(i.issuedAt, i.createdAt) >= :from
              AND COALESCE(i.issuedAt, i.createdAt) < :to
            GROUP BY YEAR(COALESCE(i.issuedAt, i.createdAt)),
                     MONTH(COALESCE(i.issuedAt, i.createdAt))
            """)
    List<Object[]> monthlyIssuedAmountInRange(
            @Param("ownerId") Long ownerId,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to);
}
