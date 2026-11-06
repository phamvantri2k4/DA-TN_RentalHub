package rentalhub_be.services;

import java.util.Optional;
import rentalhub_be.dto.bankaccount.BankAccountRequest;
import rentalhub_be.dto.bankaccount.BankAccountResponse;
import rentalhub_be.entities.UserBankAccount;

/** Quản lý tài khoản ngân hàng mặc định của chủ trọ (dùng nhận tiền hóa đơn). */
public interface UserBankAccountService {

    /** Tài khoản ngân hàng mặc định của một người dùng (theo userId). */
    Optional<UserBankAccount> readDefaultBankAccount(Long userId);

    /** Tải tài khoản mặc định dưới dạng DTO trả về cho UI (theo accountId). */
    Optional<BankAccountResponse> readDefaultBankAccountResponse(Long accountId);

    /** Tạo mới hoặc ghi đè tài khoản mặc định của người dùng (theo accountId). */
    BankAccountResponse upsertDefaultBankAccount(Long accountId, BankAccountRequest request);

    /** Xoá tài khoản mặc định của người dùng (theo accountId). */
    void deleteDefaultBankAccount(Long accountId);
}
