package rentalhub_be.scheduler;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import rentalhub_be.services.SePayPaymentService;

/**
 * Job poll giao dịch SePay định kỳ để đối soát khi không dùng webhook (demo
 * local không cần URL public). Tắt mặc định; bật qua app.sepay.poll-enabled.
 */
@Component
public class SePayPollingScheduler {

    private static final Logger logger = LoggerFactory.getLogger(SePayPollingScheduler.class);

    private final SePayPaymentService sePayPaymentService;

    public SePayPollingScheduler(SePayPaymentService sePayPaymentService) {
        this.sePayPaymentService = sePayPaymentService;
    }

    /** Mặc định mỗi 30 giây; interval cấu hình qua app.sepay.poll-interval-ms. */
    @Scheduled(
            fixedDelayString = "${app.sepay.poll-interval-ms:30000}",
            initialDelayString = "${app.sepay.poll-initial-delay-ms:20000}")
    public void pollTransactions() {
        try {
            int recorded = sePayPaymentService.pollAndReconcile();
            if (recorded > 0) {
                logger.info("[SePay] Poll đối soát: ghi nhận {} giao dịch.", recorded);
            }
        } catch (RuntimeException exception) {
            logger.error("[SePay] Poll giao dịch lỗi.", exception);
        }
    }
}
