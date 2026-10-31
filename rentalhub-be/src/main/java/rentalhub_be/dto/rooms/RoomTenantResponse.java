package rentalhub_be.dto.rooms;

import java.time.LocalDateTime;

public record RoomTenantResponse(
        Long rentalRequestId,
        Long renterId,
        String fullName,
        String phone,
        String email,
        String avatarUrl,
        String rentalStatus,
        LocalDateTime startDate,
        LocalDateTime endDate) {
}
