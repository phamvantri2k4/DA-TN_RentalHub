package rentalhub_be.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import rentalhub_be.entities.UtilityBill;

public interface UtilityBillRepository extends JpaRepository<UtilityBill, Long> {

    /** Bản ghi điện nước của một kỳ; dùng để chặn tạo trùng kỳ và lấy chỉ số cuối kỳ trước. */
    boolean existsByRoom_IdAndPeriodYearAndPeriodMonth(
            Long roomId, Integer periodYear, Integer periodMonth);

    Optional<UtilityBill> findByRoom_IdAndPeriodYearAndPeriodMonth(
            Long roomId, Integer periodYear, Integer periodMonth);

    /** Lịch sử điện nước của phòng, kỳ mới nhất trước. */
    List<UtilityBill> findByRoom_IdOrderByPeriodYearDescPeriodMonthDescIdDesc(Long roomId);

    /** Bản ghi gần nhất của phòng — nguồn lấy chỉ số điện cuối kỳ cho kỳ mới. */
    Optional<UtilityBill> findFirstByRoom_IdOrderByPeriodYearDescPeriodMonthDescIdDesc(Long roomId);
}
