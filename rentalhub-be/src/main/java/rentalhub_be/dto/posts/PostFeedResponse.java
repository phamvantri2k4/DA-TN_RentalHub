package rentalhub_be.dto.posts;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import rentalhub_be.dto.rooms.RoomImageResponse;

public record PostFeedResponse(
        Long id,
        Long roomId,
        Long hostelId,
        String hostelName,
        String hostelAddress,
        String hostelWard,
        String hostelProvince,
        BigDecimal hostelLatitude,
        BigDecimal hostelLongitude,
        String roomName,
        BigDecimal price,
        BigDecimal deposit,
        BigDecimal area,
        String title,
        String description,
        String coverImageUrl,
        List<RoomImageResponse> images,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
