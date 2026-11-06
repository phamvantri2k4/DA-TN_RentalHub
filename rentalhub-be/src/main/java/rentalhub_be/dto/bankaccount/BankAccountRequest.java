package rentalhub_be.dto.bankaccount;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Payload tạo/cập nhật tài khoản ngân hàng mặc định của chủ trọ (dùng nhận tiền
 * thanh toán hóa đơn và sinh QR VietQR). Bảng đảm bảo tối đa 1 tài khoản mặc
 * định mỗi người dùng (UQ_UserBankAccounts_DefaultPerUser) nên đây là UPSERT.
 */
public record BankAccountRequest(
        @NotBlank(message = "Vui lòng nhập mã ngân hàng (BIN)")
        @Size(max = 50, message = "Mã ngân hàng tối đa 50 ký tự")
        String bankId,

        String bankName,

        @NotBlank(message = "Vui lòng nhập số tài khoản ngân hàng")
        @Size(min = 6, max = 50, message = "Số tài khoản từ 6-50 ký tự")
        String bankAccountNo,

        @Size(max = 150, message = "Tên chủ tài khoản tối đa 150 ký tự")
        String bankAccountName) {
}
