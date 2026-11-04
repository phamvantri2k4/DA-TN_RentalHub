package rentalhub_be.controllers;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import rentalhub_be.common.response.SuccessResponse;
import rentalhub_be.config.AuthPrincipal;
import rentalhub_be.dto.invoices.CreateInvoiceRequest;
import rentalhub_be.dto.invoices.InvoiceContextResponse;
import rentalhub_be.dto.invoices.InvoiceResponse;
import rentalhub_be.services.InvoiceService;

/**
 * Hóa đơn tháng: chủ trọ mở form tạo hóa đơn theo phòng/kỳ, xem trước hạn và
 * các khoản tiền, khởi tạo hóa đơn (PENDING_UTILITY nếu chưa có điện nước).
 */
@RestController
@RequestMapping("/api/rooms/{roomId}/invoices")
public class InvoiceController {

    private final InvoiceService invoiceService;

    public InvoiceController(InvoiceService invoiceService) {
        this.invoiceService = invoiceService;
    }

    /** Dữ liệu mở form tạo hóa đơn cho một kỳ: tiền thuê, điện nước, hạn. */
    @GetMapping("/context")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<InvoiceContextResponse>> getCreateContext(
            Authentication authentication,
            @PathVariable Long roomId,
            @RequestParam("periodMonth") Integer periodMonth,
            @RequestParam("periodYear") Integer periodYear) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        InvoiceContextResponse result = invoiceService.getCreateContext(
                principal.userId(), roomId, periodMonth, periodYear);
        return ResponseEntity.ok(
                SuccessResponse.ok("Lấy thông tin tạo hóa đơn thành công", result));
    }

    /** Tạo hóa đơn của kỳ; hóa đơn đã tồn tại thì lỗi CONFLICT. */
    @PostMapping
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<InvoiceResponse>> createInvoice(
            Authentication authentication,
            @PathVariable Long roomId,
            @Valid @RequestBody CreateInvoiceRequest request) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        InvoiceResponse result = invoiceService.createInvoice(
                principal.userId(), roomId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(SuccessResponse.created("Đã tạo hóa đơn", result));
    }
}
