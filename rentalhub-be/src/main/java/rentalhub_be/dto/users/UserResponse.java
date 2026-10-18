package rentalhub_be.dto.users;

import java.time.LocalDateTime;

public record UserResponse(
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
        LocalDateTime updatedAt,
        LocalDateTime emailVerifiedAt) {
}
