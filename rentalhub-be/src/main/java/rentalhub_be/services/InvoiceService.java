package rentalhub_be.services;

import org.springframework.data.domain.Pageable;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.dto.invoices.CreateInvoiceRequest;
import rentalhub_be.dto.invoices.InvoiceContextResponse;
import rentalhub_be.dto.invoices.InvoiceDebtSummaryResponse;
import rentalhub_be.dto.invoices.InvoiceDetailResponse;
import rentalhub_be.dto.invoices.InvoiceResponse;
import rentalhub_be.entities.Invoice;
import rentalhub_be.entities.RentalContract;

public interface InvoiceService {

    /**
     * Dữ liệu mở form tạo hóa đơn của phòng cho một kỳ: tiền thuê, điện nước
     * đã lưu, hạn thanh toán tự tính và hóa đơn đã tồn tại (nếu có).
     */
    InvoiceContextResponse getCreateContext(
            Long ownerId, Long roomId, Integer periodMonth, Integer periodYear);

    /** Tạo hóa đơn thủ công cho phòng/kỳ; trùng kỳ hoặc thiếu hợp đồng thì lỗi. */
    InvoiceResponse createInvoice(Long ownerId, Long roomId, CreateInvoiceRequest request);

    /**
     * Tạo hóa đơn cho hợp đồng/kỳ (dùng bởi automation). Trùng kỳ ném lỗi;
     * có điện nước hợp lệ thì phát hành luôn, thiếu thì PENDING_UTILITY.
     */
    Invoice createInvoiceForContract(
            RentalContract contract, int periodYear, int periodMonth, String note);

    /** Chi tiết hóa đơn; chỉ chủ trọ sở hữu nhà trọ hoặc người thuê của hợp đồng. */
    InvoiceDetailResponse getInvoiceDetail(Long userId, Long invoiceId);

    /**
     * Danh sách hóa đơn theo vai trò: OWNER xem hóa đơn của hợp đồng mình sở
     * hữu, RENTER xem hóa đơn của hợp đồng mình thuê; lọc theo trạng thái nếu có.
     */
    PageResponse<InvoiceResponse> getInvoices(
            Long userId, String role, String status, Pageable pageable);

    /** Chủ trọ đánh dấu hóa đơn UNPAID/OVERDUE là đã thanh toán. */
    InvoiceDetailResponse markInvoicePaid(Long ownerId, Long invoiceId);

    /** Chủ trọ huỷ hóa đơn chưa thanh toán (PENDING_UTILITY/UNPAID/OVERDUE). */
    InvoiceDetailResponse cancelInvoice(Long ownerId, Long invoiceId);

    /**
     * Tổng nợ của chủ trọ theo hợp đồng/phòng: chỉ gồm hóa đơn OVERDUE, gộp
     * theo phòng và xếp nợ lâu nhất trước.
     */
    java.util.List<InvoiceDebtSummaryResponse> getOwnerDebtSummary(Long ownerId);

    /** Đăng ký gửi email hóa đơn ngay sau khi transaction commit. */
    void dispatchInvoiceEmailAfterCommit(Invoice invoice);
}
