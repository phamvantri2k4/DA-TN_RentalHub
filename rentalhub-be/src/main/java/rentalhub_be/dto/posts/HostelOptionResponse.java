package rentalhub_be.dto.posts;

public record HostelOptionResponse(
        Long id,
        Long ownerId,
        String name,
        String address,
        String ward,
        String province) {
}
