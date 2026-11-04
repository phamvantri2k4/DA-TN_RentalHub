package rentalhub_be.services;

import java.util.List;
import rentalhub_be.dto.utility.CalculateUtilityBillRequest;
import rentalhub_be.dto.utility.ConfirmNoChargeRequest;
import rentalhub_be.dto.utility.ConfirmNoChargeResult;
import rentalhub_be.dto.utility.UtilityBillCalculationContext;
import rentalhub_be.dto.utility.UtilityBillResponse;
import rentalhub_be.entities.UtilityBill;

public interface UtilityBillService {

    /**
     * Tính toán điện nước của phòng cho một kỳ và lưu lại. Kỳ đã tồn tại thì
     * báo trùng; chỉ số đầu kỳ tự lấy từ kỳ trước nếu chủ trọ không nhập.
     */
    UtilityBillResponse calculateAndSaveBill(Long ownerId, Long roomId, CalculateUtilityBillRequest request);

    /** Xem trước kết quả tính chưa lưu (không ghi dữ liệu). */
    UtilityBillResponse previewBill(Long ownerId, Long roomId, CalculateUtilityBillRequest request);

    /** Lịch sử điện nước đã lưu của phòng, kỳ mới nhất trước. */
    List<UtilityBillResponse> getBillHistory(Long ownerId, Long roomId);

    /** Dữ liệu mở form: kỳ gần nhất + số người đang thuê của phòng. */
    UtilityBillCalculationContext getCalculationContext(Long ownerId, Long roomId);

    /** Bản ghi điện nước đã lưu của một phòng/kỳ (đã kiểm tra quyền chủ trọ). */
    java.util.Optional<UtilityBillResponse> findBill(
            Long ownerId, Long roomId, Integer periodYear, Integer periodMonth);

    /**
     * Chủ trọ xác nhận kỳ không phát sinh điện nước: lưu bản ghi tổng 0 đã xác
     * nhận và phát hành hóa đơn chờ (nếu có) với tổng chỉ gồm tiền thuê.
     */
    ConfirmNoChargeResult confirmNoCharge(
            Long ownerId, Long roomId, ConfirmNoChargeRequest request);
}
