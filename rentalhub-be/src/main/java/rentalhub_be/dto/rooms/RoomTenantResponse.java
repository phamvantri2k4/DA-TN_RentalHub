package rentalhub_be.dto.rooms;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Người thuê của phòng: người thuê chính lấy từ hợp đồng hiện tại
 * (nguồn CONTRACT, có tài khoản) và các người ở chung do chủ trọ nhập tay
 * (nguồn MANUAL, không cần tài khoản trên hệ thống).
 */
public record RoomTenantResponse(
        Tenant primaryTenant,
        List<Tenant> coTenants) {

    public static final String SOURCE_CONTRACT = "CONTRACT";
    public static final String SOURCE_MANUAL = "MANUAL";

    public RoomTenantResponse(Tenant primaryTenant, Tenant coTenant) {
        this(primaryTenant, coTenant == null ? List.of() : List.of(coTenant));
    }

    public record Tenant(
            Long contractId,
            Long rentalRequestId,
            Long renterId,
            Long assignmentId,
            String fullName,
            String phone,
            String email,
            String avatarUrl,
            String contractStatus,
            String source,
            String note,
            LocalDateTime startDate,
            LocalDateTime endDate,
            BigDecimal monthlyPrice,
            BigDecimal deposit,
            Integer paymentDueDay,
            BigDecimal additionalRent) {
    }
}
