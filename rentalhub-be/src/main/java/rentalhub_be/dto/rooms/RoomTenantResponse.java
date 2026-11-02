package rentalhub_be.dto.rooms;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record RoomTenantResponse(
        Long contractId,
        Long rentalRequestId,
        Long renterId,
        String fullName,
        String phone,
        String email,
        String avatarUrl,
        String contractStatus,
        LocalDateTime startDate,
        LocalDateTime endDate,
        BigDecimal monthlyPrice,
        BigDecimal deposit,
        Integer paymentDueDay) {
}
