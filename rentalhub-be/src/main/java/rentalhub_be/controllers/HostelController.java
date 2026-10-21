package rentalhub_be.controllers;

import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.common.response.SuccessResponse;
import rentalhub_be.config.AuthPrincipal;
import rentalhub_be.common.constant.HostelStatus;
import rentalhub_be.dto.hostels.CreateHostelRequest;
import rentalhub_be.dto.hostels.HostelResponse;
import rentalhub_be.dto.hostels.UpdateHostelLocationRequest;
import rentalhub_be.dto.hostels.UpdateHostelRequest;
import rentalhub_be.dto.hostels.UpdateHostelStatusRequest;
import rentalhub_be.services.HostelService;

@RestController
@RequestMapping("/api/hostels")
public class HostelController {

    private final HostelService hostelService;

    public HostelController(HostelService hostelService) {
        this.hostelService = hostelService;
    }

    @PostMapping
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<HostelResponse>> createHostel(
            Authentication authentication,
            @Valid @RequestBody CreateHostelRequest request) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        HostelResponse result = hostelService.createHostel(principal.userId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(SuccessResponse.created("Tạo nhà trọ thành công", result));
    }

    @PatchMapping("/{hostelId}/location")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<HostelResponse>> updateLocation(
            Authentication authentication,
            @PathVariable Long hostelId,
            @Valid @RequestBody UpdateHostelLocationRequest request) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        HostelResponse result = hostelService.updateLocation(principal.userId(), hostelId, request);
        return ResponseEntity.ok(SuccessResponse.ok("Cập nhật vị trí và địa chỉ nhà trọ thành công", result));
    }

    @GetMapping
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<PageResponse<HostelResponse>>> getMyHostels(
            Authentication authentication,
            @RequestParam(value = "keyword", required = false) String keyword,
            @PageableDefault(size = 12) Pageable pageable) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        PageResponse<HostelResponse> result = hostelService.getMyHostels(principal.userId(), keyword, pageable);
        return ResponseEntity.ok(SuccessResponse.ok("Lấy danh sách nhà trọ thành công", result));
    }

    @GetMapping("/{hostelId}")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<HostelResponse>> getMyHostel(
            Authentication authentication,
            @PathVariable Long hostelId) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        HostelResponse result = hostelService.getMyHostel(principal.userId(), hostelId);
        return ResponseEntity.ok(SuccessResponse.ok("Lấy thông tin nhà trọ thành công", result));
    }

    @PutMapping("/{hostelId}")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<HostelResponse>> updateHostel(
            Authentication authentication,
            @PathVariable Long hostelId,
            @Valid @RequestBody UpdateHostelRequest request) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        HostelResponse result = hostelService.updateHostel(principal.userId(), hostelId, request);
        return ResponseEntity.ok(SuccessResponse.ok("Cập nhật thông tin nhà trọ thành công", result));
    }

    @DeleteMapping("/{hostelId}")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<Void>> deleteHostel(
            Authentication authentication,
            @PathVariable Long hostelId) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        hostelService.deleteHostel(principal.userId(), hostelId);
        return ResponseEntity.ok(SuccessResponse.ok("Xoá nhà trọ thành công", null));
    }

    @PatchMapping("/{hostelId}/status")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<HostelResponse>> updateHostelStatus(
            Authentication authentication,
            @PathVariable Long hostelId,
            @Valid @RequestBody UpdateHostelStatusRequest request) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        HostelResponse result = hostelService.updateHostelStatus(principal.userId(), hostelId, request);
        String message = HostelStatus.ACTIVE.equals(result.status())
                ? "Đã kích hoạt nhà trọ"
                : "Đã tạm ngừng nhà trọ";
        return ResponseEntity.ok(SuccessResponse.ok(message, result));
    }
}
