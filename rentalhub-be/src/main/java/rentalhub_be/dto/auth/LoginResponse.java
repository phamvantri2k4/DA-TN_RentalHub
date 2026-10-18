package rentalhub_be.dto.auth;

import rentalhub_be.dto.users.UserResponse;

public record LoginResponse(
        String accessToken,
        String refreshToken,
        String tokenType,
        long expiresIn,
        long refreshExpiresIn,
        UserResponse user) {
}
