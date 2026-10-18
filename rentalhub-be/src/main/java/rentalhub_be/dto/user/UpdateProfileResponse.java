package rentalhub_be.dto.user;

public record UpdateProfileResponse(
        UserProfileDetail profile,
        EmailChangeChallenge emailChange) {
}
