package rentalhub_be.dto.rooms;

import java.time.LocalDateTime;

public record RoomImageResponse(
        Long id,
        Long roomId,
        String imageUrl,
        Integer sortOrder,
        LocalDateTime createdAt) {
}
