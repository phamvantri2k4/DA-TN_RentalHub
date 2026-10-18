package rentalhub_be.dto.otp;

public record ChangePasswordPayload(
        Long accountId,
        String encodedPassword) {
}
