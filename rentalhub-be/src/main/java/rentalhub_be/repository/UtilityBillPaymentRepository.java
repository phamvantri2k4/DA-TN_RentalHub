package rentalhub_be.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import rentalhub_be.entities.UtilityBillPayment;

public interface UtilityBillPaymentRepository
        extends JpaRepository<UtilityBillPayment, Long> {

    /** Lịch sử thanh toán của một hóa đơn, mới nhất trước. */
    List<UtilityBillPayment> findByInvoice_IdOrderByPaidAtDescIdDesc(Long invoiceId);

    /** Lịch sử thanh toán của một phòng (mọi kỳ), mới nhất trước. */
    @Query("SELECT p FROM UtilityBillPayment p JOIN p.invoice i "
            + "WHERE i.rentalContract.room.id = :roomId "
            + "ORDER BY p.paidAt DESC, p.id DESC")
    List<UtilityBillPayment> findByRoom(@Param("roomId") Long roomId);

    /** Khóa idempotency: đã có giao dịch với mã tham chiếu này chưa. */
    boolean existsByTransactionReference(String transactionReference);

    Optional<UtilityBillPayment> findByTransactionReference(String transactionReference);

    /** Tổng tiền đã nhận thành công của một hóa đơn (thanh toán một phần). */
    @Query("SELECT COALESCE(SUM(p.amount), 0) FROM UtilityBillPayment p "
            + "WHERE p.invoice.id = :invoiceId AND p.status = 'SUCCESS'")
    java.math.BigDecimal sumSuccessAmountByInvoiceId(@Param("invoiceId") Long invoiceId);

    /** Tổng tiền đã nhận thành công của nhiều hóa đơn, gộp theo hóa đơn. */
    @Query("SELECT p.invoice.id, COALESCE(SUM(p.amount), 0) FROM UtilityBillPayment p "
            + "WHERE p.invoice.id IN :invoiceIds AND p.status = 'SUCCESS' "
            + "GROUP BY p.invoice.id")
    List<Object[]> sumSuccessAmountByInvoiceIds(@Param("invoiceIds") List<Long> invoiceIds);

    /** Tổng tiền đã thanh toán thành công toàn hệ thống (dashboard admin). */
    @Query("SELECT COALESCE(SUM(p.amount), 0) FROM UtilityBillPayment p "
            + "WHERE p.status = 'SUCCESS'")
    java.math.BigDecimal sumSuccessAmount();

    /** Tổng tiền đã thanh toán thành công của một chủ trọ (dashboard owner). */
    @Query("SELECT COALESCE(SUM(p.amount), 0) FROM UtilityBillPayment p "
            + "WHERE p.status = 'SUCCESS' AND p.invoice.rentalContract.owner.id = :ownerId")
    java.math.BigDecimal sumSuccessAmountByOwnerId(@Param("ownerId") Long ownerId);

    /** Tổng tiền thanh toán thành công của các hóa đơn chưa thanh toán đủ (thanh toán một phần toàn sàn). */
    @Query("SELECT COALESCE(SUM(p.amount), 0) FROM UtilityBillPayment p "
            + "WHERE p.status = 'SUCCESS' AND p.invoice.status != 'PAID'")
    java.math.BigDecimal sumPartialSuccessAmount();

    /** Tổng tiền thanh toán thành công của các hóa đơn chưa thanh toán đủ (thanh toán một phần của chủ trọ). */
    @Query("SELECT COALESCE(SUM(p.amount), 0) FROM UtilityBillPayment p "
            + "WHERE p.status = 'SUCCESS' AND p.invoice.status != 'PAID' AND p.invoice.rentalContract.owner.id = :ownerId")
    java.math.BigDecimal sumPartialSuccessAmountByOwnerId(@Param("ownerId") Long ownerId);

    /**
     * Tiền thanh toán một phần (hóa đơn chưa PAID) trong kỳ, cộng vào "đã thu".
     * ownerId = null là toàn hệ thống (dashboard admin).
     */
    @Query("SELECT COALESCE(SUM(p.amount), 0) FROM UtilityBillPayment p "
            + "WHERE p.status = 'SUCCESS' AND p.invoice.status <> 'PAID' "
            + "AND (:ownerId IS NULL OR p.invoice.rentalContract.owner.id = :ownerId) "
            + "AND p.paidAt >= :from AND p.paidAt < :to")
    java.math.BigDecimal sumPartialSuccessInRange(
            @Param("ownerId") Long ownerId,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to);

    /** Tiền thanh toán một phần trong kỳ, gộp theo năm/tháng — biểu đồ 12 tháng. */
    @Query("SELECT YEAR(p.paidAt), MONTH(p.paidAt), COALESCE(SUM(p.amount), 0) "
            + "FROM UtilityBillPayment p "
            + "WHERE p.status = 'SUCCESS' AND p.invoice.status <> 'PAID' "
            + "AND (:ownerId IS NULL OR p.invoice.rentalContract.owner.id = :ownerId) "
            + "AND p.paidAt >= :from AND p.paidAt < :to "
            + "GROUP BY YEAR(p.paidAt), MONTH(p.paidAt)")
    List<Object[]> monthlyPartialSuccessInRange(
            @Param("ownerId") Long ownerId,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to);
}
