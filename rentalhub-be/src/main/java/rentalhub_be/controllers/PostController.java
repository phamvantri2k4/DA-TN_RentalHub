package rentalhub_be.controllers;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import rentalhub_be.common.response.SuccessResponse;
import rentalhub_be.config.AuthPrincipal;
import rentalhub_be.dto.posts.CreatePostRequest;
import rentalhub_be.dto.posts.PostResponse;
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
                .body(SuccessResponse.created("Đăng tin thành công", result));
    }
}
