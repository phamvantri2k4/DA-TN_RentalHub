package rentalhub_be.dto.rooms;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record RoomSearchResponse(
        Long id,
        Long hostelId,
        String hostelName,
        String hostelAddress,
        String hostelWard,
        String hostelProvince,
        BigDecimal hostelLatitude,
        BigDecimal hostelLongitude,
        Long ownerId,
        String name,
        String description,
        BigDecimal price,
        BigDecimal deposit,
        BigDecimal area,
        String status,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
