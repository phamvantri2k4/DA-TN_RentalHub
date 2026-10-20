package rentalhub_be.scheduler;

import java.time.LocalDateTime;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import rentalhub_be.services.AccountService;
import rentalhub_be.services.UserService;

@Component
public class AccountDeletionScheduler {

    private static final Logger logger = LoggerFactory.getLogger(AccountDeletionScheduler.class);

    private final AccountService accountService;
    private final UserService userService;

    public AccountDeletionScheduler(AccountService accountService, UserService userService) {
        this.accountService = accountService;
        this.userService = userService;
    }

    @Scheduled(
            fixedDelayString = "${app.account-deletion.purge-interval-ms:3600000}",
            initialDelayString = "${app.account-deletion.purge-initial-delay-ms:60000}")
    public void purgeExpiredAccounts() {
        LocalDateTime now = LocalDateTime.now();
        List<Long> accountIds;
        try {
            accountIds = accountService.findIdsReadyForDeletion(now);
        } catch (RuntimeException exception) {
            logger.error("[AccountDeletion] Không thể tìm tài khoản hết thời hạn chờ xoá.", exception);
            return;
        }

        if (accountIds.isEmpty()) {
            logger.debug("[AccountDeletion] Không có tài khoản nào hết thời hạn chờ xoá.");
            return;
        }

        logger.info("[AccountDeletion] Bắt đầu xoá vĩnh viễn {} tài khoản hết thời hạn chờ.", accountIds.size());
        int deleted = 0;
        for (Long accountId : accountIds) {
            try {
                if (userService.purgeExpiredAccount(accountId, now)) {
                    deleted++;
                }
            } catch (RuntimeException exception) {
                logger.error("[AccountDeletion] Không thể xoá tài khoản {}. Sẽ thử lại ở lần chạy sau.",
                        accountId, exception);
            }
        }
        logger.info("[AccountDeletion] Đã xoá vĩnh viễn {}/{} tài khoản hết thời hạn chờ.", deleted, accountIds.size());
    }
}
