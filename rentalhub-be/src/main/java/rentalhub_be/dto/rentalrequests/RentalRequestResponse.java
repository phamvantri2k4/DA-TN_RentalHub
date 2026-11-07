package rentalhub_be.dto.rentalrequests;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record RentalRequestResponse(
        Long id,
        Long roomId,
        String roomName,
        String hostelName,
        Long hostelId,
        Long renterId,
        String renterName,
        String requestType,
        String status,
        String roomStatus,
        BigDecimal roomPrice,
        BigDecimal roomDeposit,
        String note,
        LocalDateTime sentAt,
        LocalDateTime updatedAt) {
}
