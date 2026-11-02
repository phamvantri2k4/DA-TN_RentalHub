package rentalhub_be.controllers;

import jakarta.validation.Valid;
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
import rentalhub_be.common.response.SuccessResponse;
import rentalhub_be.config.AuthPrincipal;
import rentalhub_be.dto.contracts.CreateContractRequest;
import rentalhub_be.dto.contracts.RentalContractResponse;
import rentalhub_be.dto.contracts.UpdateContractRequest;
import rentalhub_be.dto.contracts.UpdateContractStatusRequest;
import rentalhub_be.services.RentalContractService;

@RestController
@RequestMapping("/api/contracts")
public class RentalContractController {

    private final RentalContractService rentalContractService;

    public RentalContractController(RentalContractService rentalContractService) {
        this.rentalContractService = rentalContractService;
    }

    @PostMapping
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<RentalContractResponse>> createContract(
            Authentication authentication,
            @Valid @RequestBody CreateContractRequest request) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        RentalContractResponse result = rentalContractService.createContract(
                principal.userId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(SuccessResponse.created("Tạo hợp đồng thuê thành công", result));
    }

    @GetMapping("/rental-requests/{requestId}")
    @PreAuthorize("hasAnyRole('RENTER', 'OWNER')")
    public ResponseEntity<SuccessResponse<RentalContractResponse>> getContractByRentalRequest(
            Authentication authentication,
            @PathVariable Long requestId) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        RentalContractResponse result = rentalContractService.getOrCreateByRentalRequest(
                principal.userId(), principal.role(), requestId);
        return ResponseEntity.ok(
                SuccessResponse.ok("Lấy hợp đồng thuê thành công", result));
    }

    @PatchMapping("/{contractId}")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<RentalContractResponse>> updateContract(
            Authentication authentication,
            @PathVariable Long contractId,
            @Valid @RequestBody UpdateContractRequest request) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        RentalContractResponse result = rentalContractService.updateContract(
                principal.userId(), contractId, request);
        return ResponseEntity.ok(
                SuccessResponse.ok("Cập nhật hợp đồng thuê thành công", result));
    }

    @PatchMapping("/{contractId}/status")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<RentalContractResponse>> updateContractStatus(
            Authentication authentication,
            @PathVariable Long contractId,
            @Valid @RequestBody UpdateContractStatusRequest request) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        RentalContractResponse result = rentalContractService.updateContractStatus(
                principal.userId(), contractId, request);
        return ResponseEntity.ok(
                SuccessResponse.ok("Cập nhật trạng thái hợp đồng thành công", result));
    }
}
