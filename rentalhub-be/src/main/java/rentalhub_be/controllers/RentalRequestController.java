package rentalhub_be.controllers;

import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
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
import rentalhub_be.common.constant.RentalRequestType;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.common.response.SuccessResponse;
import rentalhub_be.config.AuthPrincipal;
import rentalhub_be.dto.rentalrequests.CreateRentalRequest;
import rentalhub_be.dto.rentalrequests.RentalRequestResponse;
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
            @PageableDefault(size = 9) Pageable pageable) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        PageResponse<RentalRequestResponse> result = rentalRequestService.getRentalRequests(
                principal.userId(), principal.role(), status, pageable);
        return ResponseEntity.ok(
                SuccessResponse.ok("Lấy danh sách yêu cầu thuê thành công", result));
    }
}
