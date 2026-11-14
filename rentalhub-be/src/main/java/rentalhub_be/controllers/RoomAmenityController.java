package rentalhub_be.controllers;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import rentalhub_be.common.response.SuccessResponse;
import rentalhub_be.config.AuthPrincipal;
import rentalhub_be.dto.rooms.RoomAmenitiesResponse;
import rentalhub_be.dto.rooms.UpdateRoomAmenitiesRequest;
import rentalhub_be.services.RoomAmenityService;

/**
 * API gán tiện ích cho phòng (bảng {@code RoomAmenities}). Bổ sung theo hướng cộng thêm (additive):
 * không đổi {@code CreateRoomRequest}/{@code UpdateRoomRequest}/{@code RoomResponse} hiện có.
 */
@RestController
@RequestMapping("/api/rooms/{roomId}/amenities")
public class RoomAmenityController {

    private final RoomAmenityService roomAmenityService;

    public RoomAmenityController(RoomAmenityService roomAmenityService) {
        this.roomAmenityService = roomAmenityService;
    }

    @GetMapping
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<RoomAmenitiesResponse>> getRoomAmenities(
            Authentication authentication,
            @PathVariable Long roomId) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        RoomAmenitiesResponse result = roomAmenityService.getRoomAmenities(principal.userId(), roomId);
        return ResponseEntity.ok(SuccessResponse.ok("Lấy tiện ích phòng thành công", result));
    }

    @PutMapping
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<RoomAmenitiesResponse>> updateRoomAmenities(
            Authentication authentication,
            @PathVariable Long roomId,
            @Valid @RequestBody UpdateRoomAmenitiesRequest request) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        RoomAmenitiesResponse result = roomAmenityService.updateRoomAmenities(principal.userId(), roomId, request);
        return ResponseEntity.ok(SuccessResponse.ok("Cập nhật tiện ích phòng thành công", result));
    }
}
