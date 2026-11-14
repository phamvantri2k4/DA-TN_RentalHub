package rentalhub_be.controllers;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.common.response.SuccessResponse;
import rentalhub_be.config.AuthPrincipal;
import rentalhub_be.dto.reviews.ContractReviewEligibilityResponse;
import rentalhub_be.dto.reviews.CreateReviewRequest;
import rentalhub_be.dto.reviews.OwnerReviewSummaryResponse;
import rentalhub_be.dto.reviews.ReviewModerationRequest;
import rentalhub_be.dto.reviews.ReviewResponse;
import rentalhub_be.dto.reviews.UpdateReviewRequest;
import rentalhub_be.services.ReviewService;
import rentalhub_be.services.RoomReviewSummaryService;
import rentalhub_be.dto.reviews.RoomReviewSummaryResponse;

/**
 * Đánh giá uy tín chủ trọ: review gắn với RentalContract + Tenant + Owner,
 * không phụ thuộc Post/Room.
 */
@RestController
@RequestMapping("/api/reviews")
public class ReviewController {

    private final ReviewService reviewService;
    private final RoomReviewSummaryService roomReviewSummaryService;

    public ReviewController(ReviewService reviewService, RoomReviewSummaryService roomReviewSummaryService) {
        this.reviewService = reviewService;
        this.roomReviewSummaryService = roomReviewSummaryService;
    }

    @PostMapping
    @PreAuthorize("hasRole('RENTER')")
    public ResponseEntity<SuccessResponse<ReviewResponse>> create(
            Authentication authentication,
            @Valid @RequestBody CreateReviewRequest request) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        ReviewResponse result = reviewService.create(principal, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(SuccessResponse.created("Tạo đánh giá thành công", result));
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasRole('RENTER')")
    public ResponseEntity<SuccessResponse<ReviewResponse>> update(
            Authentication authentication,
            @PathVariable Long id,
            @Valid @RequestBody UpdateReviewRequest request) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        ReviewResponse result = reviewService.update(principal, id, request);
        return ResponseEntity.ok(SuccessResponse.ok("Cập nhật đánh giá thành công", result));
    }

    @GetMapping("/mine")
    @PreAuthorize("hasRole('RENTER')")
    public ResponseEntity<SuccessResponse<PageResponse<ReviewResponse>>> listMine(
            Authentication authentication,
            @PageableDefault(size = 9) Pageable pageable) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        PageResponse<ReviewResponse> result = reviewService.listMine(principal, pageable);
        return ResponseEntity.ok(SuccessResponse.ok("Lấy danh sách đánh giá thành công", result));
    }

    @GetMapping("/owners/{ownerId}/reviews")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<SuccessResponse<PageResponse<ReviewResponse>>> listByOwner(
            @PathVariable Long ownerId,
            @PageableDefault(size = 5) Pageable pageable) {
        PageResponse<ReviewResponse> result = reviewService.listByOwner(ownerId, pageable);
        return ResponseEntity.ok(SuccessResponse.ok("Lấy danh sách đánh giá chủ trọ thành công", result));
    }

    @GetMapping("/owners/{ownerId}/reviews/summary")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<SuccessResponse<OwnerReviewSummaryResponse>> getOwnerSummary(
            @PathVariable Long ownerId) {
        OwnerReviewSummaryResponse result = reviewService.getSummary(ownerId);
        return ResponseEntity.ok(SuccessResponse.ok("Lấy thống kê đánh giá chủ trọ thành công", result));
    }

    /** Tổng hợp đánh giá VISIBLE gắn với snapshot RoomId; không phụ thuộc bài đăng hiện tại. */
    @GetMapping("/rooms/{roomId}/summary")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<SuccessResponse<RoomReviewSummaryResponse>> getRoomSummary(
            @PathVariable Long roomId) {
        RoomReviewSummaryResponse result = roomReviewSummaryService.getSummary(roomId);
        return ResponseEntity.ok(SuccessResponse.ok("Lấy tổng quan đánh giá phòng thành công", result));
    }

    @PostMapping("/rooms/{roomId}/summary/refresh")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<SuccessResponse<RoomReviewSummaryResponse>> refreshRoomSummary(
            @PathVariable Long roomId) {
        RoomReviewSummaryResponse result = roomReviewSummaryService.refreshSummary(roomId);
        return ResponseEntity.ok(SuccessResponse.ok("Đã cập nhật tổng quan đánh giá", result));
    }

    /** Admin kiểm duyệt nội dung: chỉ ẩn/hiện, không xóa dữ liệu gốc. */
    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SuccessResponse<ReviewResponse>> moderate(
            @PathVariable Long id,
            @Valid @RequestBody ReviewModerationRequest request) {
        ReviewResponse result = reviewService.moderate(id, request.status());
        return ResponseEntity.ok(SuccessResponse.ok("Cập nhật trạng thái đánh giá thành công", result));
    }
}
