package rentalhub_be.dto.auth;

public record RefreshResponse(
        String accessToken,
        String tokenType,
        long expiresIn) {
}
