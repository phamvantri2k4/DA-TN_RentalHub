package rentalhub_be.services;

import java.util.Optional;
import rentalhub_be.dto.user.UserProfileDetail;
import rentalhub_be.entities.User;

public interface UserService {

    UserProfileDetail getMyProfile(Long accountId);

    Optional<User> findByEmail(String email);

    Optional<User> findByAccountId(Long accountId);

    boolean existsByEmail(String email);

    boolean existsByPhone(String phone);

    User save(User user);
}
