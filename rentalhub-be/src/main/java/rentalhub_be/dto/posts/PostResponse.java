package rentalhub_be.dto.posts;

import java.time.LocalDateTime;

public record PostResponse(
        Long id,
        Long roomId,
        Long hostelId,
        String hostelName,
        String roomName,
        String title,
        String description,
        String status,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
