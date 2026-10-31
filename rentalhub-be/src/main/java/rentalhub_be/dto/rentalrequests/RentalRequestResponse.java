package rentalhub_be.dto.rentalrequests;

import java.time.LocalDateTime;

public record RentalRequestResponse(
        Long id,
        Long roomId,
        String roomName,
        String hostelName,
        Long renterId,
        String renterName,
        String requestType,
        String status,
        String roomStatus,
        String note,
        LocalDateTime sentAt,
        LocalDateTime updatedAt) {
}
