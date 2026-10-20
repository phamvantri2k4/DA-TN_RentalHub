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
import rentalhub_be.common.constant.AccountStatus;
import rentalhub_be.entities.Account;
import rentalhub_be.entities.User;
import rentalhub_be.services.AccountService;
import rentalhub_be.services.UserService;

@Component
@Order(2)
public class DataInitializer implements ApplicationRunner {

    private static final Logger logger = LoggerFactory.getLogger(DataInitializer.class);

    private final AccountService accountService;
    private final UserService userService;
    private final PasswordEncoder passwordEncoder;
    private final String adminUsername;
    private final String adminEmail;
    private final String adminPassword;

    public DataInitializer(AccountService accountService, UserService userService,
            PasswordEncoder passwordEncoder,
            @Value("${app.admin.username:}") String adminUsername,
            @Value("${app.admin.email:}") String adminEmail,
            @Value("${app.admin.password:}") String adminPassword) {
        this.accountService = accountService;
        this.userService = userService;
        this.passwordEncoder = passwordEncoder;
        this.adminUsername = adminUsername;
        this.adminEmail = adminEmail;
        this.adminPassword = adminPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (accountService.existsByRole("ADMIN")) {
            logger.info("Tài khoản ADMIN đã tồn tại, bỏ qua khởi tạo.");
            return;
        }
        if (accountService.existsByUsername(adminUsername)) {
            logger.warn("Username '{}' đã tồn tại, không tạo tài khoản ADMIN.", adminUsername);
            return;
        }
        if (userService.existsByEmail(adminEmail)) {
            logger.warn("Email '{}' đã tồn tại, không tạo tài khoản ADMIN.", adminEmail);
            return;
        }

        Account account = new Account();
        account.setUsername(adminUsername);
        account.setPasswordHash(passwordEncoder.encode(adminPassword));
        account.setRole("ADMIN");
        account.setStatus(AccountStatus.ACTIVE);
        Account savedAccount = accountService.save(account);

        User user = new User();
        user.setAccount(savedAccount);
        user.setFullName("Quản trị viên");
        user.setEmail(adminEmail);
        userService.save(user);

        logger.info("Đã tạo tài khoản ADMIN '{}'.", adminUsername);
    }
}
