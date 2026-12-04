package rentalhub_be.mapper;

import java.util.List;
import org.springframework.stereotype.Component;
import rentalhub_be.dto.posts.AdminPostResponse;
import rentalhub_be.dto.posts.PostDetailResponse;
import rentalhub_be.dto.posts.PostFeedResponse;
import rentalhub_be.dto.posts.PostResponse;
import rentalhub_be.dto.posts.RoomListingManagementResponse;
import rentalhub_be.dto.rooms.RoomImageResponse;
import rentalhub_be.entities.Hostel;
import rentalhub_be.entities.Post;
import rentalhub_be.entities.Room;
import rentalhub_be.entities.User;

@Component
public class PostMapper {

    public PostResponse toResponse(Post post) {
        Room room = post.getRoom();
        return new PostResponse(
                post.getId(),
                room.getId(),
                room.getHostel().getId(),
                room.getHostel().getName(),
                room.getName(),
                post.getTitle(),
                post.getDescription(),
                post.getStatus(),
                post.getCreatedAt(),
                post.getUpdatedAt());
    }

    public PostFeedResponse toFeedResponse(Post post, String coverImageUrl) {
        return toFeedResponse(post, coverImageUrl, List.of());
    }

    public PostFeedResponse toFeedResponse(Post post, String coverImageUrl,
            List<RoomImageResponse> images) {
        Room room = post.getRoom();
        Hostel hostel = room.getHostel();
        return new PostFeedResponse(
                post.getId(),
                room.getId(),
                hostel.getId(),
                hostel.getName(),
                hostel.getAddress(),
                hostel.getWard(),
                hostel.getProvince(),
                hostel.getLatitude(),
                hostel.getLongitude(),
                room.getName(),
                room.getPrice(),
                room.getDeposit(),
                room.getArea(),
                post.getTitle(),
                post.getDescription(),
                coverImageUrl,
                images,
                post.getCreatedAt(),
                post.getUpdatedAt());
    }

    /** Phòng + tin đăng hiện tại cho màn quản lý tin đăng theo phòng. */
    public RoomListingManagementResponse toRoomListingManagement(Room room, Post post,
            String coverImageUrl) {
        RoomListingManagementResponse.Listing listing = post == null ? null
                : new RoomListingManagementResponse.Listing(
                        post.getId(),
                        post.getTitle(),
                        post.getStatus(),
                        coverImageUrl,
                        post.getUpdatedAt());
        return new RoomListingManagementResponse(
                room.getId(),
                room.getName(),
                room.getStatus(),
                room.getPrice(),
                room.getDeposit(),
                room.getArea(),
                room.getHostel().getId(),
                room.getHostel().getName(),
                listing);
    }

    public PostDetailResponse toDetailResponse(Post post, List<RoomImageResponse> images) {
        Room room = post.getRoom();
        Hostel hostel = room.getHostel();
        return new PostDetailResponse(
                post.getId(),
                room.getId(),
                hostel.getId(),
                hostel.getName(),
                hostel.getAddress(),
                hostel.getWard(),
                hostel.getProvince(),
                hostel.getLatitude(),
                hostel.getLongitude(),
                room.getName(),
                room.getPrice(),
                room.getDeposit(),
                room.getArea(),
                room.getStatus(),
                post.getTitle(),
                post.getDescription(),
                post.getStatus(),
                images,
                post.getCreatedAt(),
                post.getUpdatedAt());
    }

    public AdminPostResponse toAdminResponse(Post post, String coverImageUrl, List<RoomImageResponse> images) {
        Room room = post.getRoom();
        Hostel hostel = room.getHostel();
        User owner = hostel.getOwner();
        return new AdminPostResponse(
                post.getId(),
                post.getTitle(),
                post.getDescription(),
                post.getStatus(),
                post.getCreatedAt(),
                post.getUpdatedAt(),
                room.getId(),
                room.getName(),
                room.getPrice(),
                room.getDeposit(),
                room.getArea(),
                room.getStatus(),
                hostel.getId(),
                hostel.getName(),
                hostel.getAddress(),
                hostel.getWard(),
                hostel.getProvince(),
                owner != null ? owner.getId() : null,
                owner != null ? owner.getFullName() : "",
                owner != null ? owner.getEmail() : "",
                owner != null ? owner.getPhone() : "",
                owner != null ? owner.getAvatarUrl() : null,
                coverImageUrl,
                images != null ? images : List.of());
    }
}
