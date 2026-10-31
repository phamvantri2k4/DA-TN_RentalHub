package rentalhub_be.controllers;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import rentalhub_be.common.constant.RentalRequestType;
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
}
