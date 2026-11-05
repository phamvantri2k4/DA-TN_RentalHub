package rentalhub_be.scheduler;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import rentalhub_be.common.constant.RentalContractStatus;
import rentalhub_be.entities.RentalContract;
import rentalhub_be.services.InvoiceAutomationService;
import rentalhub_be.services.InvoiceEmailService;
import rentalhub_be.services.RentalContractService;

/**
 * Job tự động hóa hóa đơn:
 * <ul>
 *   <li>chạy hằng ngày: tạo hóa đơn hợp đồng ACTIVE trong cửa sổ 3 kỳ,
 *       nhắc chủ trọ D-3, chuyển OVERDUE, nhắc người thuê quá hạn,
 *       cảnh báo chủ trọ công nợ quá hạn, giải quyết PENDING_UTILITY;</li>
 *   <li>chạy lặp 15 phút: retry email hóa đơn gửi thất bại (tối đa 5 lần)
 *       và thu hồi log SENDING treo.</li>
 * </ul>
 * Mỗi mục xử lý trong try/catch riêng nên lỗi một hợp đồng không dừng phần còn lại.
 */
@Component
public class InvoiceAutomationScheduler {

    private static final Logger logger = LoggerFactory.getLogger(InvoiceAutomationScheduler.class);

    /** Cửa sổ tạo hóa đơn: tháng trước, tháng hiện tại, tháng kế tiếp. */
    private static final int SCHEDULE_WINDOW_MONTHS = 1;

    private final RentalContractService rentalContractService;
    private final InvoiceAutomationService invoiceAutomationService;
    private final InvoiceEmailService invoiceEmailService;
    private final Clock clock;
    private final int emailRetryMinutes;

    public InvoiceAutomationScheduler(
            RentalContractService rentalContractService,
            InvoiceAutomationService invoiceAutomationService,
            InvoiceEmailService invoiceEmailService,
            Clock clock,
            @Value("${app.invoice.email-retry-minutes:15}") int emailRetryMinutes) {
        this.rentalContractService = rentalContractService;
        this.invoiceAutomationService = invoiceAutomationService;
        this.invoiceEmailService = invoiceEmailService;
        this.clock = clock;
        this.emailRetryMinutes = emailRetryMinutes;
    }

    /** Job hằng ngày 08:00 giờ Việt Nam: tạo hóa đơn, nhắc chủ trọ, overdue. */
    @Scheduled(cron = "${app.invoice.scheduler.cron:0 0 8 * * *}", zone = "Asia/Ho_Chi_Minh")
    public void runDailyInvoiceJobs() {
        LocalDate today = LocalDate.now(clock);
        logger.info("[InvoiceAutomation] Bắt đầu job hóa đơn ngày {}.", today);

        int transitioned = 0;
        int reminded = 0;
        int alerted = 0;
        int resolved = 0;
        List<RentalContract> activeContracts =
                rentalContractService.findByStatus(RentalContractStatus.ACTIVE);
        for (RentalContract contract : activeContracts) {
            for (int offset = -SCHEDULE_WINDOW_MONTHS; offset <= SCHEDULE_WINDOW_MONTHS; offset++) {
                LocalDate anchor = today.plusMonths(offset).withDayOfMonth(1);
                int periodYear = anchor.getYear();
                int periodMonth = anchor.getMonthValue();
                try {
                    invoiceAutomationService.ensureInvoiceForPeriod(
                            contract, periodYear, periodMonth, today);
                } catch (RuntimeException exception) {
                    logger.error("[InvoiceAutomation] Tạo hóa đơn hợp đồng {} kỳ {}/{} lỗi.",
                            contract.getId(), periodMonth, periodYear, exception);
                }
                try {
                    invoiceAutomationService.remindOwnerIfNeeded(
                            contract, periodYear, periodMonth, today);
                } catch (RuntimeException exception) {
                    logger.error("[InvoiceAutomation] Nhắc chủ trọ hợp đồng {} kỳ {}/{} lỗi.",
                            contract.getId(), periodMonth, periodYear, exception);
                }
            }
        }

        try {
            transitioned = invoiceAutomationService.transitionOverdueInvoices(today);
        } catch (RuntimeException exception) {
            logger.error("[InvoiceAutomation] Chuyển hóa đơn OVERDUE lỗi.", exception);
        }

        try {
            reminded = invoiceAutomationService.remindRentersOfOverdueInvoices(today);
        } catch (RuntimeException exception) {
            logger.error("[InvoiceAutomation] Nhắc người thuê quá hạn lỗi.", exception);
        }

        try {
            alerted = invoiceAutomationService.notifyOwnersOfOverdueInvoices(today);
        } catch (RuntimeException exception) {
            logger.error("[InvoiceAutomation] Cảnh báo chủ trọ công nợ lỗi.", exception);
        }

        try {
            resolved = invoiceAutomationService.resolvePendingInvoicesForEndedContracts(
                    LocalDateTime.now(clock));
        } catch (RuntimeException exception) {
            logger.error("[InvoiceAutomation] Giải quyết hóa đơn chờ lỗi.", exception);
        }

        logger.info("[InvoiceAutomation] Job ngày xong: chuyển {} OVERDUE, nhắc {} người thuê,"
                        + " cảnh báo {} chủ trọ, giải quyết {} chờ.",
                transitioned, reminded, alerted, resolved);
    }

    /** Job 15 phút: thu hồi log SENDING treo và retry email FAILED còn lượt. */
    @Scheduled(
            fixedDelayString = "${app.invoice.email-retry-interval-ms:900000}",
            initialDelayString = "${app.invoice.email-retry-initial-delay-ms:60000}")
    public void retryFailedInvoiceEmails() {
        LocalDateTime now = LocalDateTime.now(clock);
        try {
            int reaped = invoiceEmailService.reapStaleSendingLogs(
                    now.minusMinutes(emailRetryMinutes));
            if (reaped > 0) {
                logger.info("[InvoiceEmail] Đã thu hồi {} log SENDING treo.", reaped);
            }
        } catch (RuntimeException exception) {
            logger.error("[InvoiceEmail] Thu hồi log SENDING treo lỗi.", exception);
        }

        try {
            int retried = invoiceEmailService.retryFailedEmails(
                    now.minusMinutes(emailRetryMinutes), now);
            if (retried > 0) {
                logger.info("[InvoiceEmail] Đã retry {} email hóa đơn thất bại.", retried);
            }
        } catch (RuntimeException exception) {
            logger.error("[InvoiceEmail] Retry email hóa đơn lỗi.", exception);
        }
    }
}
