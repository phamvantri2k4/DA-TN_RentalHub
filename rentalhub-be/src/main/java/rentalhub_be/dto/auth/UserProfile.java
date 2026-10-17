package rentalhub_be.dto.auth;

public record UserProfile(
        Long accountId,
        Long userId,
        String username,
        String email,
        String fullName,
        String role,
        String avatarUrl) {
}
