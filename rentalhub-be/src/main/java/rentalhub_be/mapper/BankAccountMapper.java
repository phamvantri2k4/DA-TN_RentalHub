package rentalhub_be.mapper;

import java.time.format.DateTimeFormatter;
import org.springframework.stereotype.Component;
import rentalhub_be.dto.bankaccount.BankAccountResponse;
import rentalhub_be.entities.UserBankAccount;

/** Map giữa entity tài khoản ngân hàng và DTO trả về cho UI hồ sơ. */
@Component
public class BankAccountMapper {

    private static final DateTimeFormatter DATE_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public BankAccountResponse toResponse(UserBankAccount account) {
        return new BankAccountResponse(
                account.getId(),
                account.getBankId(),
                account.getBankName(),
                account.getBankAccountNo(),
                account.getBankAccountName(),
                account.isDefault(),
                account.getCreatedAt() != null ? account.getCreatedAt().format(DATE_TIME) : null,
                account.getUpdatedAt() != null ? account.getUpdatedAt().format(DATE_TIME) : null);
    }
}
