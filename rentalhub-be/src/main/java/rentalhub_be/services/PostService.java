package rentalhub_be.services;

import java.util.List;
import org.springframework.data.domain.Pageable;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.dto.posts.CreatePostRequest;
import rentalhub_be.dto.posts.PostDetailResponse;
import rentalhub_be.dto.posts.PostFeedResponse;
import rentalhub_be.dto.posts.PostResponse;
import rentalhub_be.dto.posts.UpdatePostRequest;
import rentalhub_be.dto.posts.UpdatePostStatusRequest;

public interface PostService {

    PostResponse createPost(Long ownerId, CreatePostRequest request);

    PostResponse updatePost(Long ownerId, Long postId, UpdatePostRequest request);

    List<Long> getActiveRoomIds(Long ownerId, Long hostelId);

    PostDetailResponse getMyPost(Long ownerId, Long postId);

    PostResponse getActivePostByRoom(Long ownerId, Long roomId);

    PageResponse<PostResponse> getMyPosts(Long ownerId, String keyword, Pageable pageable);

    PageResponse<PostFeedResponse> getPublishedFeed(Pageable pageable);

    /**
     * Xem chi tiết một tin đăng đã xuất bản — mọi người dùng đã đăng nhập
     * (dùng cho trang bài đăng riêng, ví dụ điều hướng từ khung chat).
     */
    PostFeedResponse getPublishedPostDetail(Long postId);

    void deletePost(Long ownerId, Long postId);

    PostResponse updatePostStatus(Long ownerId, Long postId, UpdatePostStatusRequest request);
}
