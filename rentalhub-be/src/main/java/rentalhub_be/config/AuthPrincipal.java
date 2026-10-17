package rentalhub_be.config;

public record AuthPrincipal(
        Long accountId,
        Long userId,
        String username,
        String email,
        String fullName,
        String role) {
}
