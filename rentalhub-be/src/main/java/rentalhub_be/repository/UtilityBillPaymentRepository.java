package rentalhub_be.repository;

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
}
