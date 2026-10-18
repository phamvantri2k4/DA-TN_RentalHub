package rentalhub_be.dto.user;

public record EmailChangeChallenge(
        String tempToken,
        String pendingEmail) {
}
