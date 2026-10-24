package rentalhub_be.mapper;

import org.springframework.stereotype.Component;
import rentalhub_be.dto.posts.PostResponse;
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
}
