package rentalhub_be.dto.otp;

public record AccountCreationPayload(
        String username,
        String fullName,
        String email,
        String phone,
        String role,
        String encodedPassword) {
}
