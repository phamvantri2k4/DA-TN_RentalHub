package rentalhub_be.dto.contracts;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record RentalContractResponse(
        Long id,
        Long rentalRequestId,
        Long roomId,
        String roomName,
        String hostelName,
        String hostelAddress,
        Long ownerId,
        String ownerName,
        String ownerPhone,
        String ownerEmail,
        Long renterId,
        String renterName,
        String renterPhone,
        String renterEmail,
        LocalDateTime startDate,
        LocalDateTime endDate,
        BigDecimal monthlyPrice,
        BigDecimal deposit,
        Integer paymentDueDay,
        String terms,
        String status,
        LocalDateTime endedAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
