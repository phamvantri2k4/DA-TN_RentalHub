package rentalhub_be.controllers;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.data.domain.Pageable;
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
import rentalhub_be.common.constant.RoomStatus;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.common.response.SuccessResponse;
import rentalhub_be.common.specification.SearchRequest;
import rentalhub_be.config.AuthPrincipal;
import rentalhub_be.dto.rooms.AssignTenantRequest;
import rentalhub_be.dto.rooms.CreateRoomRequest;
import rentalhub_be.dto.rooms.MoveOutTenantRequest;
import rentalhub_be.dto.rooms.RoomResponse;
import rentalhub_be.dto.rooms.RoomSearchResponse;
import rentalhub_be.dto.rooms.RoomTenantResponse;
import rentalhub_be.dto.rooms.UpdateRoomRequest;
import rentalhub_be.dto.rooms.UpdateRoomStatusRequest;
import rentalhub_be.services.RoomService;

@RestController
@RequestMapping("/api/rooms")
public class RoomController {

    private final RoomService roomService;

    public RoomController(RoomService roomService) {
        this.roomService = roomService;
    }

    @PostMapping
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<RoomResponse>> createRoom(
            Authentication authentication,
            @Valid @RequestBody CreateRoomRequest request) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        RoomResponse result = roomService.createRoom(principal.userId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(SuccessResponse.created("Tạo phòng thành công", result));
    }

    @PutMapping("/{roomId}")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<RoomResponse>> updateRoom(
            Authentication authentication,
            @PathVariable Long roomId,
            @Valid @RequestBody UpdateRoomRequest request) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        RoomResponse result = roomService.updateRoom(principal.userId(), roomId, request);
        return ResponseEntity.ok(SuccessResponse.ok("Cập nhật thông tin phòng thành công", result));
    }

    @GetMapping("/{roomId}")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<RoomResponse>> getMyRoom(
            Authentication authentication,
            @PathVariable Long roomId) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        RoomResponse result = roomService.getMyRoom(principal.userId(), roomId);
        return ResponseEntity.ok(SuccessResponse.ok("Lấy thông tin phòng thành công", result));
    }

    @GetMapping
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<List<RoomResponse>>> getMyHostelRooms(
            Authentication authentication,
            @RequestParam Long hostelId) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        List<RoomResponse> result = roomService.getMyHostelRooms(principal.userId(), hostelId);
        return ResponseEntity.ok(SuccessResponse.ok("Lấy danh sách phòng thành công", result));
    }

    @DeleteMapping("/{roomId}")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<Void>> deleteRoom(
            Authentication authentication,
            @PathVariable Long roomId) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        roomService.deleteRoom(principal.userId(), roomId);
        return ResponseEntity.ok(SuccessResponse.ok("Xoá phòng thành công", null));
    }

    @PatchMapping("/{roomId}/status")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<RoomResponse>> updateRoomStatus(
            Authentication authentication,
            @PathVariable Long roomId,
            @Valid @RequestBody UpdateRoomStatusRequest request) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        RoomResponse result = roomService.updateRoomStatus(principal.userId(), roomId, request);
        String message = switch (result.status()) {
            case RoomStatus.AVAILABLE -> "Đã mở cho thuê phòng";
            case RoomStatus.RENTED -> "Đã đánh dấu phòng đã thuê";
            case RoomStatus.UNAVAILABLE -> "Đã tạm ngừng cho thuê phòng";
            default -> "Cập nhật trạng thái phòng thành công";
        };
        return ResponseEntity.ok(SuccessResponse.ok(message, result));
    }

    @GetMapping("/{roomId}/tenant")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<RoomTenantResponse>> getRoomTenant(
            Authentication authentication,
            @PathVariable Long roomId) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        RoomTenantResponse result = roomService.getRoomTenant(principal.userId(), roomId);
        return ResponseEntity.ok(SuccessResponse.ok("Lấy thông tin người thuê thành công", result));
    }

    @PostMapping("/{roomId}/tenant")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<RoomTenantResponse>> assignTenant(
            Authentication authentication,
            @PathVariable Long roomId,
            @Valid @RequestBody AssignTenantRequest request) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        RoomTenantResponse result = roomService.assignTenant(principal.userId(), roomId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(SuccessResponse.created("Đã thêm người ở chung vào phòng", result));
    }

    @PatchMapping("/{roomId}/tenant/{tenantAssignmentId}/move-out")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<RoomTenantResponse>> moveOutTenant(
            Authentication authentication,
            @PathVariable Long roomId,
            @PathVariable Long tenantAssignmentId,
            @Valid @RequestBody MoveOutTenantRequest request) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        RoomTenantResponse result = roomService.moveOutTenant(
                principal.userId(), roomId, tenantAssignmentId, request);
        return ResponseEntity.ok(SuccessResponse.ok("Đã ghi nhận người ở chung chuyển đi", result));
    }

    @PostMapping("/search")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<SuccessResponse<PageResponse<RoomSearchResponse>>> searchRooms(
            @RequestBody SearchRequest request,
            @PageableDefault(size = 9) Pageable pageable) {
        PageResponse<RoomSearchResponse> result = roomService.searchRooms(request, pageable);
        return ResponseEntity.ok(SuccessResponse.ok("Tìm kiếm phòng thành công", result));
    }

    @PostMapping("/hostel/{hostelId}/search")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<PageResponse<RoomResponse>>> searchHostelRooms(
            Authentication authentication,
            @PathVariable Long hostelId,
            @RequestBody SearchRequest request,
            @PageableDefault(size = 12) Pageable pageable) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        PageResponse<RoomResponse> result = roomService.searchHostelRooms(
                principal.userId(), hostelId, request, pageable);
        return ResponseEntity.ok(SuccessResponse.ok("Tìm kiếm phòng thành công", result));
    }
}
