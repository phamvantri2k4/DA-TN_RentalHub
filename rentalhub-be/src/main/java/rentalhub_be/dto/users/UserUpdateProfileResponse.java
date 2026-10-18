package rentalhub_be.dto.users;

public record UserUpdateProfileResponse(
        UserResponse profile,
        EmailChangeChallenge emailChange) {

    public record EmailChangeChallenge(
            String tempToken,
            String pendingEmail) {
    }
}
