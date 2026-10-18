package rentalhub_be.dto.otp;

public record ChangeEmailPayload(
        Long accountId,
        String newEmail) {
}
