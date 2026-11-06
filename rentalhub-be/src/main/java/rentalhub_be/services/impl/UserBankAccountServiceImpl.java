package rentalhub_be.services.impl;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.dto.bankaccount.BankAccountRequest;
import rentalhub_be.dto.bankaccount.BankAccountResponse;
import rentalhub_be.entities.User;
import rentalhub_be.entities.UserBankAccount;
import rentalhub_be.mapper.BankAccountMapper;
import rentalhub_be.repository.UserBankAccountRepository;
import rentalhub_be.services.UserBankAccountService;
import rentalhub_be.services.UserService;

/**
 * Upsert tài khoản ngân hàng mặc định của chủ trọ. Bảng có
 * {@code UQ_UserBankAccounts_DefaultPerUser} (cột generated DefaultUserId) nên
 * một người dùng chỉ có tối đa 1 tài khoản mặc định — thao tác ghi luôn là: tìm
 * bản mặc định cũ, cập nhật nếu có, tạo mới nếu chưa. Vì tài khoản này được dùng
 * cho thanh toán nên SOP: chỉ chủ trọ (OWNER) gọi qua controller.
 */
@Service
public class UserBankAccountServiceImpl implements UserBankAccountService {

    private final UserBankAccountRepository userBankAccountRepository;
    private final UserService userService;
    private final BankAccountMapper bankAccountMapper;

    public UserBankAccountServiceImpl(UserBankAccountRepository userBankAccountRepository,
            UserService userService, BankAccountMapper bankAccountMapper) {
        this.userBankAccountRepository = userBankAccountRepository;
        this.userService = userService;
        this.bankAccountMapper = bankAccountMapper;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UserBankAccount> readDefaultBankAccount(Long userId) {
        List<UserBankAccount> accounts = userBankAccountRepository.findDefaultByUserId(userId);
        return accounts.isEmpty() ? Optional.empty() : Optional.of(accounts.get(0));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<BankAccountResponse> readDefaultBankAccountResponse(Long accountId) {
        return userService.findByAccountId(accountId)
                .map(user -> readDefaultBankAccount(user.getId()))
                .flatMap(o -> o)
                .map(bankAccountMapper::toResponse);
    }

    @Override
    @Transactional
    public BankAccountResponse upsertDefaultBankAccount(Long accountId,
            BankAccountRequest request) {
        User user = requireUser(accountId);

        String bankId = normalize(request.bankId());
        String bankAccountNo = normalize(request.bankAccountNo());
        if (bankId == null || bankId.isBlank()
                || bankAccountNo == null || bankAccountNo.isBlank()) {
            throw new AppException(ErrorCode.BANK_ACCOUNT_INVALID,
                    "Mã ngân hàng và số tài khoản không được để trống.",
                    HttpStatus.BAD_REQUEST);
        }

        Long userId = user.getId();
        List<UserBankAccount> existing = userBankAccountRepository.findDefaultByUserId(userId);
        UserBankAccount account = existing.isEmpty() ? new UserBankAccount() : existing.get(0);
        account.setUser(user);
        account.setBankId(bankId);
        account.setBankName(normalize(request.bankName()));
        account.setBankAccountNo(bankAccountNo);
        account.setBankAccountName(normalize(request.bankAccountName()));
        account.setDefault(true);
        account.setUpdatedAt(LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")));

        try {
            userBankAccountRepository.save(account);
        } catch (DataIntegrityViolationException exception) {
            throw new AppException(ErrorCode.BANK_ACCOUNT_INVALID,
                    "Số tài khoản này đã được dùng cho một người dùng khác.",
                    HttpStatus.CONFLICT);
        }
        return bankAccountMapper.toResponse(account);
    }

    @Override
    @Transactional
    public void deleteDefaultBankAccount(Long accountId) {
        Long userId = requireUser(accountId).getId();
        List<UserBankAccount> existing = userBankAccountRepository.findDefaultByUserId(userId);
        if (existing.isEmpty()) {
            throw new AppException(ErrorCode.BANK_ACCOUNT_NOT_FOUND,
                    "Chưa có tài khoản ngân hàng mặc định.",
                    HttpStatus.NOT_FOUND);
        }
        userBankAccountRepository.delete(existing.get(0));
    }

    private User requireUser(Long accountId) {
        return userService.findByAccountId(accountId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND,
                        "Không tìm thấy người dùng.", HttpStatus.NOT_FOUND));
    }

    private static String normalize(String value) {
        return value == null ? null : value.trim();
    }

    // TODO: nếu cần nhiều tài khoản mặc định hơn sau này, bỏ unique DefaultUserId
    // và quản lý cờ isDefault thủ công trong migration versioned.
}
