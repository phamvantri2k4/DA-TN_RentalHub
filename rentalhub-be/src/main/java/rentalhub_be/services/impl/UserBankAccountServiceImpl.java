package rentalhub_be.services.impl;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rentalhub_be.entities.UserBankAccount;
import rentalhub_be.repository.UserBankAccountRepository;
import rentalhub_be.services.UserBankAccountService;

/** Chỉ đọc tài khoản ngân hàng mặc định; tính năng hóa đơn không ghi bảng này. */
@Service
public class UserBankAccountServiceImpl implements UserBankAccountService {

    private final UserBankAccountRepository userBankAccountRepository;

    public UserBankAccountServiceImpl(UserBankAccountRepository userBankAccountRepository) {
        this.userBankAccountRepository = userBankAccountRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.Optional<UserBankAccount> readDefaultBankAccount(Long userId) {
        List<UserBankAccount> accounts =
                userBankAccountRepository.findDefaultByUserId(userId);
        return accounts.isEmpty()
                ? java.util.Optional.empty()
                : java.util.Optional.of(accounts.get(0));
    }
}
