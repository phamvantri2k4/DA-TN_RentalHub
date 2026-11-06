package rentalhub_be.services;

import java.util.List;
import rentalhub_be.dto.invoices.PaymentQrResponse;
import rentalhub_be.dto.sepay.SePayTransaction;

/**
 * Tích hợp SePay: sinh QR thanh toán cho hóa đơn và đối soát giao dịch tiền
 * vào (webhook hoặc poll API) để tự động ghi nhận thanh toán.
 */
public interface SePayPaymentService {

    /**
     * Mã QR thanh toán của hóa đơn cho người xem (chủ trọ hoặc người thuê của
     * hợp đồng): số tiền còn nợ, nội dung chuyển khoản là mã tham chiếu hóa đơn.
     */
    PaymentQrResponse createPaymentQr(Long userId, Long invoiceId);

    /**
     * Đối soát một loạt giao dịch: khớp mã INV{id} trong nội dung chuyển khoản
     * với hóa đơn, ghi nhận payment một phần/đủ qua InvoiceService.recordPayment.
     * Trùng mã giao dịch (webhook gửi lại) được bỏ qua một cách an toàn.
     *
     * @return số giao dịch được ghi nhận thành công.
     */
    int reconcileTransactions(List<SePayTransaction> transactions);

    /**
     * Poll danh sách giao dịch qua SePay API v2 (sandbox hoặc live tùy token)
     * rồi đối soát. Tắt khi poll-disabled hoặc chưa có API token.
     */
    int pollAndReconcile();
}
