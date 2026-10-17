package rentalhub_be.mapper;

import org.springframework.stereotype.Component;
import rentalhub_be.dto.otp.RegisterPayload;
import rentalhub_be.entities.Account;
import rentalhub_be.entities.User;

@Component
public class AuthMapper {

    public Account toAccount(RegisterPayload payload) {
        Account account = new Account();
        account.setUsername(payload.username());
        account.setPasswordHash(payload.encodedPassword());
        account.setRole(payload.role() == null || payload.role().isBlank() ? "RENTER" : payload.role());
        account.setStatus("ACTIVE");
        return account;
    }

    public User toUser(RegisterPayload payload, Account account) {
        User user = new User();
        user.setAccount(account);
        user.setFullName(payload.fullName());
        user.setEmail(payload.email());
        user.setPhone(payload.phone());
        return user;
    }
}
