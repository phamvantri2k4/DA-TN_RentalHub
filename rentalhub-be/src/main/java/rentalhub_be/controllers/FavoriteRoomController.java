package rentalhub_be.controllers;

import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.common.response.SuccessResponse;
import rentalhub_be.config.AuthPrincipal;
import rentalhub_be.dto.rooms.RoomSearchResponse;
import rentalhub_be.services.FavoriteRoomService;

@RestController
@RequestMapping("/api/favorites/rooms")
public class FavoriteRoomController {

    private final FavoriteRoomService favoriteRoomService;

    public FavoriteRoomController(FavoriteRoomService favoriteRoomService) {
        this.favoriteRoomService = favoriteRoomService;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<SuccessResponse<PageResponse<RoomSearchResponse>>> getFavoriteRooms(
            Authentication authentication,
            @PageableDefault(size = 9) Pageable pageable) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        PageResponse<RoomSearchResponse> result = favoriteRoomService.getFavoriteRooms(
                principal.userId(), pageable);
        return ResponseEntity.ok(
                SuccessResponse.ok("Lấy danh sách phòng yêu thích thành công", result));
    }

    @GetMapping("/ids")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<SuccessResponse<List<Long>>> getFavoriteRoomIds(
            Authentication authentication) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        List<Long> result = favoriteRoomService.getFavoriteRoomIds(principal.userId());
        return ResponseEntity.ok(
                SuccessResponse.ok("Lấy danh sách mã phòng yêu thích thành công", result));
    }

    @PostMapping("/{roomId}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<SuccessResponse<Void>> addFavoriteRoom(
            Authentication authentication,
            @PathVariable Long roomId) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        favoriteRoomService.addFavoriteRoom(principal.userId(), roomId);
        return ResponseEntity.ok(
                SuccessResponse.ok("Đã thêm phòng vào danh sách yêu thích", null));
    }

    @DeleteMapping("/{roomId}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<SuccessResponse<Void>> removeFavoriteRoom(
            Authentication authentication,
            @PathVariable Long roomId) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        favoriteRoomService.removeFavoriteRoom(principal.userId(), roomId);
        return ResponseEntity.ok(
                SuccessResponse.ok("Đã bỏ phòng khỏi danh sách yêu thích", null));
    }
}
