package rentalhub_be.dto.posts;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PostFeedResponse(
        Long id,
        Long roomId,
        Long hostelId,
        String hostelName,
        String hostelAddress,
        String hostelWard,
        String hostelProvince,
        String roomName,
        BigDecimal price,
        BigDecimal deposit,
        BigDecimal area,
        String title,
        String description,
        String coverImageUrl,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
