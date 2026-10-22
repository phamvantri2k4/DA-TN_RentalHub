package rentalhub_be.dto.rooms;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record RoomResponse(
        Long id,
        Long hostelId,
        String hostelName,
        String name,
        String description,
        BigDecimal price,
        BigDecimal deposit,
        BigDecimal area,
        String status,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
