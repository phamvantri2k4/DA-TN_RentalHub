package rentalhub_be.dto.posts;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import rentalhub_be.dto.rooms.RoomImageResponse;

public record AdminPostResponse(
        Long id,
        String title,
        String description,
        String status,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        // Room info
        Long roomId,
        String roomName,
        BigDecimal price,
        BigDecimal deposit,
        BigDecimal area,
        String roomStatus,
        // Hostel info
        Long hostelId,
        String hostelName,
        String hostelAddress,
        String hostelWard,
        String hostelProvince,
        // Owner info
        Long ownerId,
        String ownerName,
        String ownerEmail,
        String ownerPhone,
        String ownerAvatarUrl,
        // Images
        String coverImageUrl,
        List<RoomImageResponse> images) {
}
