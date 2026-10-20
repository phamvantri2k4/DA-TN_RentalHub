package rentalhub_be.services.impl;

import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.entities.Account;
import rentalhub_be.repository.AccountRepository;
import rentalhub_be.services.AccountService;

@Service
public class AccountServiceImpl implements AccountService {

    private final AccountRepository accountRepository;

    public AccountServiceImpl(AccountRepository accountRepository) {
        this.accountRepository = accountRepository;
    }

    @Override
    public Optional<Account> findById(Long accountId) {
        return accountRepository.findById(accountId);
    }

    @Override
    public Optional<Account> findByUsername(String username) {
        return accountRepository.findByUsername(username);
    }

    @Override
    public boolean existsByUsername(String username) {
        return accountRepository.existsByUsername(username);
    }

    @Override
    public boolean existsByRole(String role) {
        return accountRepository.findFirstByRole(role).isPresent();
    }

    @Override
    @Transactional
    public Account save(Account account) {
        return accountRepository.save(account);
    }

    @Override
    @Transactional
    public void delete(Account account) {
        accountRepository.delete(account);
    }

    @Override
    @Transactional(readOnly = true)
    public Account getActiveAccount(Long accountId) {
        return accountRepository.findById(accountId)
                .filter(found -> "ACTIVE".equals(found.getStatus()))
                .orElseThrow(() -> new AppException(ErrorCode.AUTH_UNAUTHORIZED,
                        "Phiên đăng nhập không còn hiệu lực. Vui lòng đăng nhập lại.", HttpStatus.UNAUTHORIZED));
    }
}
