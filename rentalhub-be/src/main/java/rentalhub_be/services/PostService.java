package rentalhub_be.services;

import java.util.List;
import rentalhub_be.dto.posts.CreatePostRequest;
import rentalhub_be.dto.posts.PostResponse;

public interface PostService {

    PostResponse createPost(Long ownerId, CreatePostRequest request);

    List<Long> getActiveRoomIds(Long ownerId, Long hostelId);
}
