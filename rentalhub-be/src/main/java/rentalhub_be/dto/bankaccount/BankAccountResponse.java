package rentalhub_be.dto.bankaccount;

/**
 * Tài khoản ngân hàng mặc định của chủ trọ — hiển thị trên hồ sơ và dùng để
 * sinh hướng dẫn chuyển khoản + mã QR thanh toán hóa đơn.
 */
public record BankAccountResponse(
        Long id,
        String bankId,
        String bankName,
        String bankAccountNo,
        String bankAccountName,
        boolean isDefault,
        String createdAt,
        String updatedAt) {
}
