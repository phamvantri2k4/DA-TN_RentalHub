package rentalhub_be.controllers;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import rentalhub_be.common.response.SuccessResponse;
import rentalhub_be.config.AuthPrincipal;
import rentalhub_be.dto.utility.CalculateUtilityBillRequest;
import rentalhub_be.dto.utility.ConfirmNoChargeRequest;
import rentalhub_be.dto.utility.ConfirmNoChargeResult;
import rentalhub_be.dto.utility.UtilityBillCalculationContext;
import rentalhub_be.dto.utility.UtilityBillResponse;
import rentalhub_be.services.UtilityBillService;

/** Tính điện nước theo phòng và kỳ thanh toán — chỉ chủ trọ sở hữu phòng. */
@RestController
@RequestMapping("/api/rooms/{roomId}/utility-bills")
public class UtilityBillController {

    private final UtilityBillService utilityBillService;

    public UtilityBillController(UtilityBillService utilityBillService) {
        this.utilityBillService = utilityBillService;
    }

    /** Xem trước kết quả tính (chưa lưu) để chủ trọ kiểm tra trước khi xác nhận. */
    @PostMapping("/preview")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<UtilityBillResponse>> previewBill(
            Authentication authentication,
            @PathVariable Long roomId,
            @Valid @RequestBody CalculateUtilityBillRequest request) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        UtilityBillResponse result = utilityBillService.previewBill(
                principal.userId(), roomId, request);
        return ResponseEntity.ok(SuccessResponse.ok("Tính toán điện nước thành công", result));
    }

    /** Tính và lưu bản ghi điện nước của kỳ; mỗi phòng mỗi kỳ chỉ một bản ghi. */
    @PostMapping
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<UtilityBillResponse>> calculateBill(
            Authentication authentication,
            @PathVariable Long roomId,
            @Valid @RequestBody CalculateUtilityBillRequest request) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        UtilityBillResponse result = utilityBillService.calculateAndSaveBill(
                principal.userId(), roomId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(SuccessResponse.created("Đã lưu kết quả tính điện nước", result));
    }

    /** Lịch sử điện nước đã lưu của phòng, kỳ mới nhất trước. */
    @GetMapping
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<List<UtilityBillResponse>>> getBillHistory(
            Authentication authentication,
            @PathVariable Long roomId) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        List<UtilityBillResponse> result = utilityBillService.getBillHistory(
                principal.userId(), roomId);
        return ResponseEntity.ok(SuccessResponse.ok("Lấy lịch sử điện nước thành công", result));
    }

    /** Dữ liệu mở form: kỳ gần nhất (chỉ số cuối kỳ) + số người đang thuê. */
    @GetMapping("/context")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<UtilityBillCalculationContext>> getCalculationContext(
            Authentication authentication,
            @PathVariable Long roomId) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        UtilityBillCalculationContext result = utilityBillService.getCalculationContext(
                principal.userId(), roomId);
        return ResponseEntity.ok(
                SuccessResponse.ok("Lấy thông tin tính điện nước thành công", result));
    }

    /**
     * Xem bản ghi điện nước đã lưu của một kỳ (để mở form hóa đơn hiển thị
     * đúng số liệu kỳ đó).
     */
    @GetMapping("/period")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<UtilityBillResponse>> findBill(
            Authentication authentication,
            @PathVariable Long roomId,
            @org.springframework.web.bind.annotation.RequestParam("periodMonth")
            Integer periodMonth,
            @org.springframework.web.bind.annotation.RequestParam("periodYear")
            Integer periodYear) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        java.util.Optional<UtilityBillResponse> result = utilityBillService.findBill(
                principal.userId(), roomId, periodYear, periodMonth);
        return result
                .map(bill -> ResponseEntity.ok(
                        SuccessResponse.ok("Lấy bản ghi điện nước thành công", bill)))
                .orElseGet(() -> ResponseEntity.ok(SuccessResponse.ok(
                        "Kỳ này chưa có bản ghi điện nước", null)));
    }

    /** Xác nhận kỳ không phát sinh điện nước; hóa đơn chờ sẽ được phát hành. */
    @PostMapping("/confirm-no-charge")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<ConfirmNoChargeResult>> confirmNoCharge(
            Authentication authentication,
            @PathVariable Long roomId,
            @Valid @RequestBody ConfirmNoChargeRequest request) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        ConfirmNoChargeResult result = utilityBillService.confirmNoCharge(
                principal.userId(), roomId, request);
        return ResponseEntity.ok(SuccessResponse.ok(
                "Đã xác nhận kỳ không phát sinh điện nước", result));
    }
}
