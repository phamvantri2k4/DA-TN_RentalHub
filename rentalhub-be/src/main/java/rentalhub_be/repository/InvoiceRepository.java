package rentalhub_be.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import rentalhub_be.entities.Invoice;

public interface InvoiceRepository extends JpaRepository<Invoice, Long> {

    boolean existsByRentalContract_IdAndBillingYearAndBillingMonth(
            Long contractId, Integer billingYear, Integer billingMonth);

    Optional<Invoice> findByRentalContract_IdAndBillingYearAndBillingMonth(
            Long contractId, Integer billingYear, Integer billingMonth);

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

    @EntityGraph(attributePaths = {
            "rentalContract", "rentalContract.room", "rentalContract.room.hostel",
            "rentalContract.renter", "rentalContract.owner"
    })
    @Query("SELECT i FROM Invoice i WHERE i.id = :id")
    Optional<Invoice> findWithContractById(@Param("id") Long id);
}
