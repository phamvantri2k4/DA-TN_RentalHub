package rentalhub_be.services;

import rentalhub_be.dto.invoices.CreateInvoiceRequest;
import rentalhub_be.dto.invoices.InvoiceContextResponse;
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

    /** Đăng ký gửi email hóa đơn ngay sau khi transaction commit. */
    void dispatchInvoiceEmailAfterCommit(Invoice invoice);
}
