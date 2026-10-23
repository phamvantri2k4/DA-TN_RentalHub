package rentalhub_be.controllers;

import jakarta.validation.Valid;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import rentalhub_be.common.response.SuccessResponse;
import rentalhub_be.config.AuthPrincipal;
import rentalhub_be.dto.rooms.ReorderRoomImagesRequest;
import rentalhub_be.dto.rooms.RoomImageResponse;
import rentalhub_be.services.RoomImageService;

@RestController
@RequestMapping("/api/rooms/{roomId}/images")
public class RoomImageController {

    private final RoomImageService roomImageService;

    public RoomImageController(RoomImageService roomImageService) {
        this.roomImageService = roomImageService;
    }

    @GetMapping
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<List<RoomImageResponse>>> getRoomImages(
            Authentication authentication,
            @PathVariable Long roomId) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        List<RoomImageResponse> result = roomImageService.getRoomImages(principal.userId(), roomId);
        return ResponseEntity.ok(SuccessResponse.ok("Lấy danh sách ảnh phòng thành công", result));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<List<RoomImageResponse>>> uploadRoomImages(
            Authentication authentication,
            @PathVariable Long roomId,
            @RequestParam(value = "files", required = false) List<MultipartFile> files,
            @RequestParam(value = "file", required = false) MultipartFile file) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        List<MultipartFile> uploads = new ArrayList<>();
        if (files != null) {
            uploads.addAll(files);
        }
        if (file != null) {
            uploads.add(file);
        }

        List<RoomImageResponse> result = roomImageService.uploadRoomImages(principal.userId(), roomId, uploads);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(SuccessResponse.created("Thêm ảnh phòng thành công", result));
    }

    @DeleteMapping("/{imageId}")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<Void>> deleteRoomImage(
            Authentication authentication,
            @PathVariable Long roomId,
            @PathVariable Long imageId) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        roomImageService.deleteRoomImage(principal.userId(), roomId, imageId);
        return ResponseEntity.ok(SuccessResponse.ok("Xoá ảnh phòng thành công", null));
    }

    @PatchMapping("/order")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<List<RoomImageResponse>>> reorderRoomImages(
            Authentication authentication,
            @PathVariable Long roomId,
            @Valid @RequestBody ReorderRoomImagesRequest request) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        List<RoomImageResponse> result = roomImageService.reorderRoomImages(principal.userId(), roomId, request);
        return ResponseEntity.ok(SuccessResponse.ok("Cập nhật thứ tự ảnh phòng thành công", result));
    }
}
