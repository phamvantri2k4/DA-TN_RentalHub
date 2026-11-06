package rentalhub_be.dto.invoices;

import java.math.BigDecimal;

/**
 * Thông tin mã QR thanh toán cho một hóa đơn: ảnh VietQR chứa số tài khoản
 * nhận, số tiền còn nợ và nội dung chuyển khoản là mã tham chiếu hóa đơn
 * (INV{id}) để hệ thống tự khớp giao dịch từ SePay.
 */
public record PaymentQrResponse(
        String qrImageUrl,
        String bankName,
        String bankAccountNo,
        String bankAccountName,
        BigDecimal amount,
        String content,
        String instruction) {
}
