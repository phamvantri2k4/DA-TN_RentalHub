package rentalhub_be.mapper;

import java.util.List;
import org.springframework.stereotype.Component;
import rentalhub_be.dto.posts.PostDetailResponse;
import rentalhub_be.dto.posts.PostFeedResponse;
import rentalhub_be.dto.posts.PostResponse;
import rentalhub_be.dto.rooms.RoomImageResponse;
import rentalhub_be.entities.Hostel;
import rentalhub_be.entities.Post;
import rentalhub_be.entities.Room;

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
                room.getName(),
                room.getPrice(),
                room.getDeposit(),
                room.getArea(),
                post.getTitle(),
                post.getDescription(),
                coverImageUrl,
                post.getCreatedAt(),
                post.getUpdatedAt());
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
}
