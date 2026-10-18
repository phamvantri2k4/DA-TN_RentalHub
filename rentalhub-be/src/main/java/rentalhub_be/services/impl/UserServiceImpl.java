package rentalhub_be.services.impl;

import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.dto.user.UserProfileDetail;
import rentalhub_be.entities.Account;
import rentalhub_be.entities.User;
import rentalhub_be.mapper.UserMapper;
import rentalhub_be.repository.UserRepository;
import rentalhub_be.services.AccountService;
import rentalhub_be.services.UserService;

@Service
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;
    private final AccountService accountService;
    private final UserMapper userMapper;

    public UserServiceImpl(UserRepository userRepository, AccountService accountService, UserMapper userMapper) {
        this.userRepository = userRepository;
        this.accountService = accountService;
        this.userMapper = userMapper;
    }

    @Override
    @Transactional(readOnly = true)
    public UserProfileDetail getMyProfile(Long accountId) {
        Account account = accountService.getActiveAccount(accountId);
        User user = userRepository.findByAccountId(accountId)
                .orElseThrow(this::sessionInvalid);
        return userMapper.toProfileDetail(account, user);
    }

    @Override
    public Optional<User> findByEmail(String email) {
        return userRepository.findByEmail(email);
    }

    @Override
    public Optional<User> findByAccountId(Long accountId) {
        return userRepository.findByAccountId(accountId);
    }

    @Override
    public boolean existsByEmail(String email) {
        return userRepository.existsByEmail(email);
    }

    @Override
    public boolean existsByPhone(String phone) {
        return userRepository.existsByPhone(phone);
    }

    @Override
    @Transactional
    public User save(User user) {
        return userRepository.save(user);
    }

    private AppException sessionInvalid() {
        return new AppException(ErrorCode.AUTH_UNAUTHORIZED,
                "Phiên đăng nhập không còn hiệu lực. Vui lòng đăng nhập lại.", HttpStatus.UNAUTHORIZED);
    }
}
