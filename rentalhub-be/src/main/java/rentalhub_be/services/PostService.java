package rentalhub_be.services;

import java.util.List;
import org.springframework.data.domain.Pageable;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.dto.posts.AdminPostResponse;
import rentalhub_be.dto.posts.AdminPostStatusRequest;
import rentalhub_be.dto.posts.CreatePostRequest;
import rentalhub_be.dto.posts.HostelOptionResponse;
import rentalhub_be.dto.posts.OwnerOptionResponse;
import rentalhub_be.dto.posts.PostDetailResponse;
import rentalhub_be.dto.posts.PostFeedResponse;
import rentalhub_be.dto.posts.PostResponse;
import rentalhub_be.dto.posts.RoomListingManagementResponse;
import rentalhub_be.dto.posts.UpdatePostRequest;
import rentalhub_be.dto.posts.UpdatePostStatusRequest;

public interface PostService {

    PostResponse createPost(Long ownerId, CreatePostRequest request);

    PostResponse updatePost(Long ownerId, Long postId, UpdatePostRequest request);

    List<Long> getActiveRoomIds(Long ownerId, Long hostelId);

    PostDetailResponse getMyPost(Long ownerId, Long postId);

    PostResponse getActivePostByRoom(Long ownerId, Long roomId);

    PageResponse<PostResponse> getMyPosts(Long ownerId, String keyword, Pageable pageable);

    /**
     * Màn quản lý tin đăng theo phòng: mỗi phòng thuộc chủ trọ kèm tin đăng hiện
     * tại (hoặc {@code null} nếu phòng chưa đăng tin), có lọc theo từ khoá và
     * trạng thái tin đăng.
     */
    PageResponse<RoomListingManagementResponse> getListingManagement(
            Long ownerId, String keyword, String status, Pageable pageable);

    PageResponse<PostFeedResponse> getPublishedFeed(Pageable pageable);

    /**
     * Xem chi tiết một tin đăng đã xuất bản — mọi người dùng đã đăng nhập
     * (dùng cho trang bài đăng riêng, ví dụ điều hướng từ khung chat).
     */
    PostFeedResponse getPublishedPostDetail(Long postId);

    void deletePost(Long ownerId, Long postId);

    PostResponse updatePostStatus(Long ownerId, Long postId, UpdatePostStatusRequest request);

    PageResponse<AdminPostResponse> getAdminPosts(
            Long ownerId, Long hostelId, String status, String keyword, Pageable pageable);

    /**
     * Admin kiểm duyệt bài đăng: duyệt ({@code PUBLISHED}), từ chối ({@code REJECTED}),
     * ẩn ({@code HIDDEN}) hoặc trả về chờ duyệt ({@code PENDING_REVIEW}).
     */
    AdminPostResponse updateAdminPostStatus(Long postId, AdminPostStatusRequest request);

    /** Admin duyệt bài đăng đang chờ — tương đương {@code updateAdminPostStatus(postId, PUBLISHED)}. */
    AdminPostResponse approvePost(Long postId);

    /** Admin từ chối bài đăng — tương đương {@code updateAdminPostStatus(postId, REJECTED)}. */
    AdminPostResponse rejectPost(Long postId);

    List<OwnerOptionResponse> getAdminPostOwners();

    List<HostelOptionResponse> getAdminPostHostels(Long ownerId);
}
