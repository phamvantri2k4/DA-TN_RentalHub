package rentalhub_be.controllers;

import jakarta.validation.Valid;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import rentalhub_be.common.constant.RentalRequestStatus;
import rentalhub_be.common.constant.RentalRequestType;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.common.response.SuccessResponse;
import rentalhub_be.config.AuthPrincipal;
import rentalhub_be.dto.rentalrequests.CreateRentalRequest;
import rentalhub_be.dto.rentalrequests.RentalRequestPendingSummary;
import rentalhub_be.dto.rentalrequests.RentalRequestResponse;
import rentalhub_be.dto.rentalrequests.RentalRequestTypeSummary;
import rentalhub_be.dto.rentalrequests.UpdateRentalRequestStatusRequest;
import rentalhub_be.services.RentalRequestService;

@RestController
@RequestMapping("/api/rental-requests")
public class RentalRequestController {

    private final RentalRequestService rentalRequestService;

    public RentalRequestController(RentalRequestService rentalRequestService) {
        this.rentalRequestService = rentalRequestService;
    }

    @PostMapping
    @PreAuthorize("hasRole('RENTER')")
    public ResponseEntity<SuccessResponse<RentalRequestResponse>> createRentalRequest(
            Authentication authentication,
            @Valid @RequestBody CreateRentalRequest request) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        RentalRequestResponse result = rentalRequestService.createRentalRequest(
                principal.userId(), request);
        String message = RentalRequestType.VIEWING.equals(result.requestType())
                ? "Gửi yêu cầu xem phòng thành công"
                : "Gửi yêu cầu thuê phòng thành công";
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(SuccessResponse.created(message, result));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('RENTER', 'OWNER')")
    public ResponseEntity<SuccessResponse<PageResponse<RentalRequestResponse>>> getRentalRequests(
            Authentication authentication,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) Long roomId,
            @PageableDefault(size = 9) Pageable pageable) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        PageResponse<RentalRequestResponse> result = rentalRequestService.getRentalRequests(
                principal.userId(), principal.role(), status, type, roomId, pageable);
        return ResponseEntity.ok(
                SuccessResponse.ok("Lấy danh sách yêu cầu thuê thành công", result));
    }

    /** Số yêu cầu theo từng loại trong phạm vi đang xem — tab phân loại. */
    @GetMapping("/type-summary")
    @PreAuthorize("hasAnyRole('RENTER', 'OWNER')")
    public ResponseEntity<SuccessResponse<RentalRequestTypeSummary>> getTypeSummary(
            Authentication authentication,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long roomId) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        RentalRequestTypeSummary result = rentalRequestService.getTypeSummary(
                principal.userId(), principal.role(), status, roomId);
        return ResponseEntity.ok(
                SuccessResponse.ok("Lấy số yêu cầu theo loại thành công", result));
    }

    /** Số yêu cầu PENDING cần xử lý — dùng cho badge điều hướng, polling định kỳ. */
    @GetMapping("/unread-count")
    @PreAuthorize("hasAnyRole('RENTER', 'OWNER')")
    public ResponseEntity<SuccessResponse<Long>> getUnreadCount(Authentication authentication) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        long count = rentalRequestService.countUnread(principal.userId(), principal.role());
        return ResponseEntity.ok(
                SuccessResponse.ok("Lấy số yêu cầu đang chờ xử lý thành công", count));
    }

    /** Số yêu cầu PENDING hiện tại: tổng và riêng yêu cầu trả trọ — badge điều hướng. */
    @GetMapping("/pending-summary")
    @PreAuthorize("hasAnyRole('RENTER', 'OWNER')")
    public ResponseEntity<SuccessResponse<RentalRequestPendingSummary>> getPendingSummary(
            Authentication authentication) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        RentalRequestPendingSummary result = rentalRequestService.getPendingSummary(
                principal.userId(), principal.role());
        return ResponseEntity.ok(
                SuccessResponse.ok("Lấy số yêu cầu đang chờ xử lý thành công", result));
    }

    /** Đánh dấu tất cả yêu cầu chưa đọc là đã đọc; trả về số chưa đọc còn lại. */
    @PatchMapping("/read-all")
    @PreAuthorize("hasAnyRole('RENTER', 'OWNER')")
    public ResponseEntity<SuccessResponse<Long>> markAllRead(Authentication authentication) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        rentalRequestService.markAllRead(principal.userId(), principal.role());
        long remaining = rentalRequestService.countUnread(principal.userId(), principal.role());
        return ResponseEntity.ok(
                SuccessResponse.ok("Đã đánh dấu yêu cầu thuê đã đọc", remaining));
    }

    @PatchMapping("/{requestId}/status")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<RentalRequestResponse>> updateRentalRequestStatus(
            Authentication authentication,
            @PathVariable Long requestId,
            @Valid @RequestBody UpdateRentalRequestStatusRequest request) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        RentalRequestResponse result = rentalRequestService.updateRentalRequestStatus(
                principal.userId(), requestId, request);
        String message = switch (result.status()) {
            case RentalRequestStatus.ACCEPTED -> RentalRequestType.VIEWING.equals(result.requestType())
                    ? "Đã chấp nhận yêu cầu xem phòng"
                    : "Đã xác nhận thuê phòng và tạm ẩn tin đăng";
            case RentalRequestStatus.REJECTED -> "Đã từ chối yêu cầu thuê phòng";
            default -> "Cập nhật trạng thái yêu cầu thuê thành công";
        };
        return ResponseEntity.ok(SuccessResponse.ok(message, result));
    }

    @PatchMapping("/{requestId}/confirm-rental")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<RentalRequestResponse>> confirmRental(
            Authentication authentication,
            @PathVariable Long requestId) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        RentalRequestResponse result = rentalRequestService.confirmRental(
                principal.userId(), requestId);
        return ResponseEntity.ok(
                SuccessResponse.ok("Đã xác nhận thuê phòng và ẩn tin đăng", result));
    }

    @PatchMapping("/{requestId}/cancel")
    @PreAuthorize("hasRole('RENTER')")
    public ResponseEntity<SuccessResponse<RentalRequestResponse>> cancelRentalRequest(
            Authentication authentication,
            @PathVariable Long requestId) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        RentalRequestResponse result = rentalRequestService.cancelRentalRequest(
                principal.userId(), requestId);
        return ResponseEntity.ok(
                SuccessResponse.ok("Đã huỷ yêu cầu thuê phòng", result));
    }
}
