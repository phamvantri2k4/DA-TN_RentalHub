package rentalhub_be.controllers;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import rentalhub_be.common.constant.PostStatus;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.common.response.SuccessResponse;
import rentalhub_be.config.AuthPrincipal;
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
import rentalhub_be.services.PostService;

@RestController
@RequestMapping("/api/posts")
public class PostController {

    private final PostService postService;

    public PostController(PostService postService) {
        this.postService = postService;
    }

    @GetMapping("/active-room-ids")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<List<Long>>> getActiveRoomIds(
            Authentication authentication,
            @RequestParam Long hostelId) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        List<Long> result = postService.getActiveRoomIds(principal.userId(), hostelId);
        return ResponseEntity.ok(
                SuccessResponse.ok("Lấy danh sách phòng đã có tin đăng thành công", result));
    }

    @PostMapping
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<PostResponse>> createPost(
            Authentication authentication,
            @Valid @RequestBody CreatePostRequest request) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        PostResponse result = postService.createPost(principal.userId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(SuccessResponse.created(
                        "Đã gửi tin đăng, vui lòng chờ ban quản trị duyệt", result));
    }

    @PutMapping("/{postId}")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<PostResponse>> updatePost(
            Authentication authentication,
            @PathVariable Long postId,
            @Valid @RequestBody UpdatePostRequest request) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        PostResponse result = postService.updatePost(principal.userId(), postId, request);
        String message = PostStatus.PENDING_REVIEW.equals(result.status())
                ? "Đã cập nhật tin đăng, tin sẽ hiển thị công khai sau khi ban quản trị duyệt lại"
                : "Cập nhật tin đăng thành công";
        return ResponseEntity.ok(SuccessResponse.ok(message, result));
    }

    @GetMapping("/active")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<PostResponse>> getActivePostByRoom(
            Authentication authentication,
            @RequestParam Long roomId) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        PostResponse result = postService.getActivePostByRoom(principal.userId(), roomId);
        return ResponseEntity.ok(
                SuccessResponse.ok("Lấy tin đăng đang hoạt động của phòng thành công", result));
    }

    @GetMapping("/feed")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<SuccessResponse<PageResponse<PostFeedResponse>>> getPublishedFeed(
            @PageableDefault(size = 6) Pageable pageable) {
        PageResponse<PostFeedResponse> result = postService.getPublishedFeed(pageable);
        return ResponseEntity.ok(
                SuccessResponse.ok("Lấy bảng tin bài đăng thành công", result));
    }

    /** Xem chi tiết một tin đăng đã xuất bản — điều hướng từ khung chat, bảng tin… */
    @GetMapping("/{postId}/view")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<SuccessResponse<PostFeedResponse>> getPublishedPostDetail(
            @PathVariable Long postId) {
        PostFeedResponse result = postService.getPublishedPostDetail(postId);
        return ResponseEntity.ok(
                SuccessResponse.ok("Lấy chi tiết bài đăng thành công", result));
    }

    @GetMapping("/{postId}")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<PostDetailResponse>> getMyPost(
            Authentication authentication,
            @PathVariable Long postId) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        PostDetailResponse result = postService.getMyPost(principal.userId(), postId);
        return ResponseEntity.ok(
                SuccessResponse.ok("Lấy chi tiết tin đăng thành công", result));
    }

    @GetMapping
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<PageResponse<PostResponse>>> getMyPosts(
            Authentication authentication,
            @RequestParam(value = "keyword", required = false) String keyword,
            @PageableDefault(size = 9) Pageable pageable) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        PageResponse<PostResponse> result = postService.getMyPosts(principal.userId(), keyword, pageable);
        return ResponseEntity.ok(SuccessResponse.ok("Lấy danh sách tin đăng thành công", result));
    }

    /**
     * Màn quản lý tin đăng theo phòng: mỗi phòng kèm tin đăng hiện tại (hoặc
     * chưa đăng tin), có lọc theo từ khoá và trạng thái tin đăng.
     */
    @GetMapping("/management")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<PageResponse<RoomListingManagementResponse>>> getListingManagement(
            Authentication authentication,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "status", required = false) String status,
            @PageableDefault(size = 10) Pageable pageable) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        PageResponse<RoomListingManagementResponse> result = postService.getListingManagement(
                principal.userId(), keyword, status, pageable);
        return ResponseEntity.ok(
                SuccessResponse.ok("Lấy danh sách quản lý tin đăng thành công", result));
    }

    @DeleteMapping("/{postId}")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<Void>> deletePost(
            Authentication authentication,
            @PathVariable Long postId) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        postService.deletePost(principal.userId(), postId);
        return ResponseEntity.ok(SuccessResponse.ok("Xoá tin đăng thành công", null));
    }

    @PatchMapping("/{postId}/status")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<PostResponse>> updatePostStatus(
            Authentication authentication,
            @PathVariable Long postId,
            @Valid @RequestBody UpdatePostStatusRequest request) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        PostResponse result = postService.updatePostStatus(principal.userId(), postId, request);
        return ResponseEntity.ok(
                SuccessResponse.ok("Cập nhật trạng thái tin đăng thành công", result));
    }

    @GetMapping("/admin")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SuccessResponse<PageResponse<AdminPostResponse>>> getAdminPosts(
            @RequestParam(required = false) Long ownerId,
            @RequestParam(required = false) Long hostelId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword,
            @PageableDefault(size = 15, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        PageResponse<AdminPostResponse> result = postService.getAdminPosts(
                ownerId, hostelId, status, keyword, pageable);
        return ResponseEntity.ok(SuccessResponse.ok("Lấy danh sách bài đăng thành công", result));
    }

    @PatchMapping("/admin/{postId}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SuccessResponse<AdminPostResponse>> updateAdminPostStatus(
            @PathVariable Long postId,
            @Valid @RequestBody AdminPostStatusRequest request) {
        AdminPostResponse result = postService.updateAdminPostStatus(postId, request);
        return ResponseEntity.ok(
                SuccessResponse.ok("Cập nhật trạng thái bài đăng thành công", result));
    }

    /** Admin duyệt bài đăng đang chờ → công khai trên sàn. */
    @PatchMapping("/admin/{postId}/approve")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SuccessResponse<AdminPostResponse>> approvePost(
            @PathVariable Long postId) {
        AdminPostResponse result = postService.approvePost(postId);
        return ResponseEntity.ok(SuccessResponse.ok("Duyệt bài đăng thành công", result));
    }

    /** Admin từ chối bài đăng → không công khai; chủ trọ có thể sửa và gửi lại. */
    @PatchMapping("/admin/{postId}/reject")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SuccessResponse<AdminPostResponse>> rejectPost(
            @PathVariable Long postId) {
        AdminPostResponse result = postService.rejectPost(postId);
        return ResponseEntity.ok(SuccessResponse.ok("Từ chối bài đăng thành công", result));
    }

    @GetMapping("/admin/owners")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SuccessResponse<List<OwnerOptionResponse>>> getAdminPostOwners() {
        List<OwnerOptionResponse> owners = postService.getAdminPostOwners();
        return ResponseEntity.ok(SuccessResponse.ok("Lấy danh sách chủ trọ thành công", owners));
    }

    @GetMapping("/admin/hostels")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SuccessResponse<List<HostelOptionResponse>>> getAdminPostHostels(
            @RequestParam(required = false) Long ownerId) {
        List<HostelOptionResponse> hostels = postService.getAdminPostHostels(ownerId);
        return ResponseEntity.ok(SuccessResponse.ok("Lấy danh sách nhà trọ thành công", hostels));
    }
}
