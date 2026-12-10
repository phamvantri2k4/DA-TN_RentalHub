package rentalhub_be.dto.posts;

public record OwnerOptionResponse(
        Long id,
        String fullName,
        String phone,
        String email,
        String avatarUrl,
        long postCount) {
}
