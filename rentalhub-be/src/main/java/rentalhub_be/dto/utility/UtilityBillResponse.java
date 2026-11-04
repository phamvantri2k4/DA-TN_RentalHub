package rentalhub_be.dto.utility;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Kết quả tính điện nước của một phòng trong một kỳ. Các trường tiền và chỉ
 * số đã được chốt tại thời điểm tính; dùng cho cả bản xem trước (chưa lưu)
 * lẫn bản ghi đã lưu trong lịch sử.
 */
public record UtilityBillResponse(
        Long id,
        Long roomId,
        String roomName,
        String hostelName,
        Integer periodMonth,
        Integer periodYear,
        BigDecimal previousElectricityIndex,
        BigDecimal currentElectricityIndex,
        BigDecimal electricityUnitPrice,
        BigDecimal waterUnitPrice,
        Integer tenantCount,
        BigDecimal electricityAmount,
        BigDecimal waterAmount,
        BigDecimal totalAmount,
        boolean noChargeConfirmed,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
