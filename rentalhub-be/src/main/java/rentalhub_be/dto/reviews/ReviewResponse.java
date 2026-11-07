package rentalhub_be.dto.reviews;

import java.time.LocalDateTime;

public record ReviewResponse(
        Long id,
        Long rentalContractId,
        Long tenantId,
        String tenantName,
        String tenantAvatarUrl,
        Long ownerId,
        Long roomId,
        String roomName,
        Integer rating,
        Integer ownerRating,
        String comment,
        String status,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
