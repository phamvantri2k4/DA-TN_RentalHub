package rentalhub_be.dto.hostels;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record HostelResponse(
        Long id,
        Long ownerId,
        String name,
        String address,
        String ward,
        String province,
        BigDecimal latitude,
        BigDecimal longitude,
        String description,
        String status,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        long roomCount) {
}
