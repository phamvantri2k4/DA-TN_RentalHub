package rentalhub_be.controllers;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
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
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.common.response.SuccessResponse;
import rentalhub_be.config.AuthPrincipal;
import rentalhub_be.dto.invoices.InvoiceDebtSummaryResponse;
import rentalhub_be.dto.invoices.InvoiceDetailResponse;
import rentalhub_be.dto.invoices.InvoicePaymentHistoryResponse;
import rentalhub_be.dto.invoices.InvoicePeriodOverviewResponse;
import rentalhub_be.dto.invoices.InvoiceResponse;
import rentalhub_be.dto.invoices.PaymentQrResponse;
import rentalhub_be.dto.invoices.RecordPaymentRequest;
import rentalhub_be.dto.invoices.RoomPaymentHistoryResponse;
import rentalhub_be.services.InvoiceService;
import rentalhub_be.services.SePayPaymentService;

/** Danh sách, chi tiết và quản lý trạng thái hóa đơn cho chủ trọ và người thuê. */
@RestController
@RequestMapping("/api/invoices")
public class InvoiceDetailController {

    private final InvoiceService invoiceService;
    private final SePayPaymentService sePayPaymentService;

    public InvoiceDetailController(InvoiceService invoiceService,
            SePayPaymentService sePayPaymentService) {
        this.invoiceService = invoiceService;
        this.sePayPaymentService = sePayPaymentService;
    }

    /** Danh sách hóa đơn theo vai trò (OWNER/RENTER), lọc theo trạng thái/phòng nếu có. */
    @GetMapping
    @PreAuthorize("hasAnyRole('OWNER', 'RENTER')")
    public ResponseEntity<SuccessResponse<PageResponse<InvoiceResponse>>> getInvoices(
            Authentication authentication,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "roomId", required = false) Long roomId,
            @PageableDefault(size = 12) Pageable pageable) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        PageResponse<InvoiceResponse> result = invoiceService.getInvoices(
                principal.userId(), principal.role(), status, roomId, pageable);
        return ResponseEntity.ok(SuccessResponse.ok("Lấy danh sách hóa đơn thành công", result));
    }

    /**
     * Bảng thu tiền một tháng: mỗi phòng đang thuê kèm trạng thái hóa đơn của
     * kỳ, để chủ trọ thấy ngay phòng nào đã thu, chưa thu, quá hạn hay chưa lập.
     */
    @GetMapping("/overview")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<InvoicePeriodOverviewResponse>> getPeriodOverview(
            Authentication authentication,
            @RequestParam("month") Integer month,
            @RequestParam("year") Integer year) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        InvoicePeriodOverviewResponse result = invoiceService.getPeriodOverview(
                principal.userId(), month, year);
        return ResponseEntity.ok(SuccessResponse.ok(
                "Lấy bảng thu tiền theo tháng thành công", result));
    }

    /** Chủ trọ xem phòng nào đang nợ tiền chưa trả (hóa đơn quá hạn), nợ lâu nhất trước. */
    @GetMapping("/debts")    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<List<InvoiceDebtSummaryResponse>>> getOwnerDebtSummary(
            Authentication authentication) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        List<InvoiceDebtSummaryResponse> result =
                invoiceService.getOwnerDebtSummary(principal.userId());
        return ResponseEntity.ok(SuccessResponse.ok("Lấy danh sách công nợ thành công", result));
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

    /** Chủ trọ đánh dấu hóa đơn đã thanh toán. */
    @PostMapping("/{invoiceId}/pay")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<InvoiceDetailResponse>> markInvoicePaid(
            Authentication authentication,
            @PathVariable Long invoiceId) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        InvoiceDetailResponse result = invoiceService.markInvoicePaid(
                principal.userId(), invoiceId);
        return ResponseEntity.ok(SuccessResponse.ok(
                "Đã đánh dấu hóa đơn là đã thanh toán", result));
    }

    /** Chủ trọ huỷ hóa đơn chưa thanh toán. */
    @PostMapping("/{invoiceId}/cancel")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<InvoiceDetailResponse>> cancelInvoice(
            Authentication authentication,
            @PathVariable Long invoiceId) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        InvoiceDetailResponse result = invoiceService.cancelInvoice(
                principal.userId(), invoiceId);
        return ResponseEntity.ok(SuccessResponse.ok("Đã huỷ hóa đơn", result));
    }

    /** Chủ trọ ghi nhận thanh toán cho hóa đơn (số tiền, phương thức, ngày, ghi chú). */
    @PostMapping("/{invoiceId}/payments")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<InvoicePaymentHistoryResponse>> recordPayment(
            Authentication authentication,
            @PathVariable Long invoiceId,
            @Valid @RequestBody RecordPaymentRequest request) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        InvoicePaymentHistoryResponse result = invoiceService.recordPayment(
                principal.userId(), invoiceId, request);
        return ResponseEntity.ok(SuccessResponse.ok(
                "Đã ghi nhận thanh toán", result));
    }

    /** Lịch sử thanh toán của hóa đơn (chủ trọ sở hữu hoặc người thuê hợp đồng). */
    @GetMapping("/{invoiceId}/payments")
    public ResponseEntity<SuccessResponse<InvoicePaymentHistoryResponse>> getPaymentHistory(
            Authentication authentication,
            @PathVariable Long invoiceId) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        InvoicePaymentHistoryResponse result = invoiceService.getPaymentHistory(
                principal.userId(), invoiceId);
        return ResponseEntity.ok(SuccessResponse.ok(
                "Lấy lịch sử thanh toán thành công", result));
    }

    /** Lịch sử thanh toán tiền phòng của một phòng (mọi kỳ); chỉ chủ trọ sở hữu. */
    @GetMapping("/room-payment-history")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<RoomPaymentHistoryResponse>>
            getRoomPaymentHistory(
            Authentication authentication,
            @RequestParam("roomId") Long roomId) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        RoomPaymentHistoryResponse result =
                invoiceService.getRoomPaymentHistory(principal.userId(), roomId);
        return ResponseEntity.ok(SuccessResponse.ok(
                "Lấy lịch sử thanh toán của phòng thành công", result));
    }

    /** Mã QR thanh toán của hóa đơn (VietQR từ tài khoản nhận của chủ trọ). */
    @GetMapping("/{invoiceId}/payment-qr")
    public ResponseEntity<SuccessResponse<PaymentQrResponse>> getPaymentQr(
            Authentication authentication,
            @PathVariable Long invoiceId) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        PaymentQrResponse result = sePayPaymentService.createPaymentQr(
                principal.userId(), invoiceId);
        return ResponseEntity.ok(SuccessResponse.ok(
                "Tạo mã QR thanh toán thành công", result));
    }
}
