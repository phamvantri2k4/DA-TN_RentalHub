package rentalhub_be.mapper;

import org.springframework.stereotype.Component;
import rentalhub_be.common.constant.AccountStatus;
import rentalhub_be.dto.otp.AccountCreationPayload;
import rentalhub_be.dto.users.UserResponse;
import rentalhub_be.entities.Account;
import rentalhub_be.entities.User;

@Component
public class UserMapper {

    public UserResponse toResponse(Account account, User user) {
        return new UserResponse(
                account.getId(),
                user.getId(),
                account.getUsername(),
                account.getRole(),
                account.getStatus(),
                user.getFullName(),
                user.getEmail(),
                user.getPhone(),
                user.getAddress(),
                user.getAvatarUrl(),
                user.getCreatedAt(),
                user.getUpdatedAt(),
                user.getEmailVerifiedAt());
    }

    public Account toAccount(AccountCreationPayload payload) {
        Account account = new Account();
        account.setUsername(payload.username());
        account.setPasswordHash(payload.encodedPassword());
        account.setRole(payload.role() == null || payload.role().isBlank() ? "RENTER" : payload.role());
        account.setStatus(AccountStatus.ACTIVE);
        return account;
    }

    public User toUser(AccountCreationPayload payload, Account account) {
        User user = new User();
        user.setAccount(account);
        user.setFullName(payload.fullName());
        user.setEmail(payload.email());
        user.setPhone(payload.phone());
        return user;
    }
}
