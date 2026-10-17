package rentalhub_be.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import rentalhub_be.entities.Account;
import rentalhub_be.entities.User;
import rentalhub_be.repository.AccountRepository;
import rentalhub_be.repository.UserRepository;

@Component
@Order(2)
public class DataInitializer implements ApplicationRunner {

    private static final Logger logger = LoggerFactory.getLogger(DataInitializer.class);

    private final AccountRepository accountRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String adminUsername;
    private final String adminEmail;
    private final String adminPassword;

    public DataInitializer(AccountRepository accountRepository, UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            @Value("${app.admin.username:}") String adminUsername,
            @Value("${app.admin.email:}") String adminEmail,
            @Value("${app.admin.password:}") String adminPassword) {
        this.accountRepository = accountRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.adminUsername = adminUsername;
        this.adminEmail = adminEmail;
        this.adminPassword = adminPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (accountRepository.findFirstByRole("ADMIN").isPresent()) {
            logger.info("Tài khoản ADMIN đã tồn tại, bỏ qua khởi tạo.");
            return;
        }
        if (accountRepository.existsByUsername(adminUsername)) {
            logger.warn("Username '{}' đã tồn tại, không tạo tài khoản ADMIN.", adminUsername);
            return;
        }
        if (userRepository.existsByEmail(adminEmail)) {
            logger.warn("Email '{}' đã tồn tại, không tạo tài khoản ADMIN.", adminEmail);
            return;
        }

        Account account = new Account();
        account.setUsername(adminUsername);
        account.setPasswordHash(passwordEncoder.encode(adminPassword));
        account.setRole("ADMIN");
        account.setStatus("ACTIVE");
        Account savedAccount = accountRepository.save(account);

        User user = new User();
        user.setAccount(savedAccount);
        user.setFullName("Quản trị viên");
        user.setEmail(adminEmail);
        userRepository.save(user);

        logger.info("Đã tạo tài khoản ADMIN '{}'.", adminUsername);
    }
}
