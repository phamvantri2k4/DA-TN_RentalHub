package rentalhub_be.services;

import rentalhub_be.entities.Invoice;
import rentalhub_be.entities.UserBankAccount;

public interface UserBankAccountService {

    /** Tài khoản ngân hàng mặc định của một người dùng (chỉ đọc). */
    java.util.Optional<UserBankAccount> readDefaultBankAccount(Long userId);
}
