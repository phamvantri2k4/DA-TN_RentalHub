package rentalhub_be.controllers;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import rentalhub_be.common.response.SuccessResponse;
import rentalhub_be.dto.invoices.InvoiceDetailResponse;
import rentalhub_be.services.InvoiceService;

/** Chi tiết hóa đơn cho cả chủ trọ và người thuê của hợp đồng. */
@RestController
@RequestMapping("/api/invoices")
public class InvoiceDetailController {

    private final InvoiceService invoiceService;

    public InvoiceDetailController(InvoiceService invoiceService) {
        this.invoiceService = invoiceService;
    }

    /** Trang hóa đơn /invoices/:invoiceId; payment + email status cho UI. */
    @GetMapping("/{invoiceId}")
    public ResponseEntity<SuccessResponse<InvoiceDetailResponse>> getInvoiceDetail(
            Authentication authentication,
            @PathVariable Long invoiceId) {
        var principal = (rentalhub_be.config.AuthPrincipal) authentication.getPrincipal();
        InvoiceDetailResponse result = invoiceService.getInvoiceDetail(
                principal.userId(), invoiceId);
        return ResponseEntity.ok(SuccessResponse.ok("Lấy chi tiết hóa đơn thành công", result));
    }
}
