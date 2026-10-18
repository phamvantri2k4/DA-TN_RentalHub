package rentalhub_be.mapper;

import org.springframework.stereotype.Component;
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
                user.getUpdatedAt());
    }
}
