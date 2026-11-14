package rentalhub_be.ai.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** Một kết quả phòng từ AI Search — mọi trường đều xác minh lại từ dữ liệu thật trong DB. */
public record AiRoomResultDto(
        Long postId,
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
        Double distanceKm,
        int matchScore,
        int semanticSimilarity,
        boolean hardConstraintMatch,
        List<String> matchReasons,
        Long ownerId,
        String ownerName,
        Double ownerAverageRating,
        Long ownerTotalReviews,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        List<String> amenities) {
}
