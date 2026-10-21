package rentalhub_be.controllers;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import rentalhub_be.common.response.SuccessResponse;
import rentalhub_be.config.AuthPrincipal;
import rentalhub_be.dto.hostels.CreateHostelRequest;
import rentalhub_be.dto.hostels.HostelResponse;
import rentalhub_be.dto.hostels.UpdateHostelLocationRequest;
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
}
