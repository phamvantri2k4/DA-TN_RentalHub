package rentalhub_be.dto.user;

import java.time.LocalDateTime;

public record UserProfileDetail(
        Long accountId,
        Long userId,
        String username,
        String role,
        String status,
        String fullName,
        String email,
        String phone,
        String address,
        String avatarUrl,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
