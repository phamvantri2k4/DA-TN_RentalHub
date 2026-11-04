package rentalhub_be.dto.utility;

import java.math.BigDecimal;

/**
 * Dữ liệu phục vụ mở form tính điện nước: kỳ đã lưu gần nhất (nếu có) để tự
 * điền chỉ số đầu kỳ, và số người đang thuê để tính tiền nước. Không bắt
 * owner nhập lại chỉ số cuối kỳ trước.
 */
public record UtilityBillCalculationContext(
        Long lastPeriodYear,
        Integer lastPeriodMonth,
        BigDecimal lastElectricityIndex,
        Integer currentTenantCount) {
}
