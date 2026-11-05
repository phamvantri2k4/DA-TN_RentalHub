package rentalhub_be.services.impl;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import rentalhub_be.common.constant.InvoiceEmailStatus;
import rentalhub_be.common.constant.InvoiceEmailType;
import rentalhub_be.common.constant.InvoiceStatus;
import rentalhub_be.entities.Invoice;
import rentalhub_be.entities.PaymentReminderEmailLog;
import rentalhub_be.entities.RentalContract;
import rentalhub_be.repository.InvoiceRepository;
import rentalhub_be.repository.PaymentReminderEmailLogRepository;
import rentalhub_be.services.EmailService;
import rentalhub_be.services.InvoiceEmailService;

/**
 * Gửi và retry email hóa đơn. Idempotency: một email logic (hợp đồng, kỳ,
 * loại) chỉ có một log; đặt SENDING trước khi gửi, SENT/FAILED sau đó. Retry
 * tối đa 5 lần, lần thử cuối cách nhau tối thiểu 15 phút (job 15 phút).
 */
@Service
public class InvoiceEmailServiceImpl implements InvoiceEmailService {

    private static final Logger logger = LoggerFactory.getLogger(InvoiceEmailServiceImpl.class);
    static final int MAX_ATTEMPTS = 5;
    private static final String REFERENCE_PREFIX = "INV";

    private final PaymentReminderEmailLogRepository emailLogRepository;
    private final InvoiceRepository invoiceRepository;
    private final EmailService emailService;
    private final String frontendBaseUrl;

    public InvoiceEmailServiceImpl(
            PaymentReminderEmailLogRepository emailLogRepository,
            InvoiceRepository invoiceRepository,
            EmailService emailService,
            @Value("${app.frontend.base-url:http://localhost:4200}") String frontendBaseUrl) {
        this.emailLogRepository = emailLogRepository;
        this.invoiceRepository = invoiceRepository;
        this.emailService = emailService;
        this.frontendBaseUrl = frontendBaseUrl;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public String sendInvoiceIssuedEmail(Invoice invoice, LocalDateTime now) {
        Optional<PaymentReminderEmailLog> existingLog = emailLogRepository
                .findByRentalContract_IdAndBillingYearAndBillingMonthAndEmailType(
                        invoice.getRentalContract().getId(), invoice.getBillingYear(),
                        invoice.getBillingMonth(), InvoiceEmailType.INVOICE_ISSUED);
        if (existingLog.isPresent()) {
            // Chạy lại/retry đã xử lý: không tạo log thứ hai.
            return existingLog.get().getEmailStatus();
        }

        PaymentReminderEmailLog log = new PaymentReminderEmailLog();
        log.setRentalContract(invoice.getRentalContract());
        log.setBillingMonth(invoice.getBillingMonth());
        log.setBillingYear(invoice.getBillingYear());
        log.setRecipientEmail(invoice.getRentalContract().getRenter().getEmail());
        log.setEmailType(InvoiceEmailType.INVOICE_ISSUED);
        log.setDueDate(invoice.getDueDate());
        log.setEmailStatus(InvoiceEmailStatus.SENDING);
        log.setAttemptCount(1);
        log.setLastAttemptAt(now);
        log = emailLogRepository.saveAndFlush(log);

        return sendAndMark(log, invoice, now);
    }

    @Override
    @Transactional
    public int reapStaleSendingLogs(LocalDateTime staleBefore) {
        List<PaymentReminderEmailLog> stale = emailLogRepository
                .findByEmailStatusAndLastAttemptAtBefore(
                        InvoiceEmailStatus.SENDING, staleBefore);
        for (PaymentReminderEmailLog log : stale) {
            log.setEmailStatus(InvoiceEmailStatus.FAILED);
            log.setFailureReason("SENDING timeout");
        }
        if (!stale.isEmpty()) {
            emailLogRepository.saveAll(stale);
        }
        return stale.size();
    }

    @Override
    @Transactional
    public int retryFailedEmails(LocalDateTime lastAttemptBefore, LocalDateTime now) {
        // Chỉ retry email hóa đơn (INVOICE_ISSUED); email nhắc chủ trọ/người thuê
        // do job hằng ngày tự gửi lại theo luồng riêng của chúng.
        List<PaymentReminderEmailLog> failed = emailLogRepository
                .findByEmailTypeAndEmailStatusAndLastAttemptAtBeforeAndAttemptCountLessThan(
                        InvoiceEmailType.INVOICE_ISSUED, InvoiceEmailStatus.FAILED,
                        lastAttemptBefore, MAX_ATTEMPTS);
        int retried = 0;
        for (PaymentReminderEmailLog log : failed) {
            log.setEmailStatus(InvoiceEmailStatus.SENDING);
            log.setAttemptCount(log.getAttemptCount() + 1);
            log.setLastAttemptAt(now);
            emailLogRepository.saveAndFlush(log);
            Invoice invoice = invoiceRepository
                    .findByRentalContract_IdAndBillingYearAndBillingMonth(
                            log.getRentalContract().getId(), log.getBillingYear(),
                            log.getBillingMonth())
                    .orElse(null);
            sendAndMark(log, invoice, now);
            retried++;
        }
        return retried;
    }

    /** Gửi thật rồi cập nhật SENT/FAILED cho log; không ném lỗi ra ngoài. */
    private String sendAndMark(PaymentReminderEmailLog log, Invoice invoice, LocalDateTime now) {
        try {
            String recipient = log.getRecipientEmail();
            emailService.sendInvoiceIssuedEmail(recipient, buildInvoicePayload(invoice, log));
            log.setEmailStatus(InvoiceEmailStatus.SENT);
            log.setSentAt(now);
            log.setFailureReason(null);
            emailLogRepository.save(log);
            return InvoiceEmailStatus.SENT;
        } catch (RuntimeException exception) {
            log.setEmailStatus(InvoiceEmailStatus.FAILED);
            log.setFailureReason(truncate(exception.getMessage()));
            emailLogRepository.save(log);
            logger.error("[InvoiceEmail] Gửi email hóa đơn kỳ {}/{} tới {} lỗi.",
                    log.getBillingMonth(), log.getBillingYear(), log.getRecipientEmail(), exception);
            return InvoiceEmailStatus.FAILED;
        }
    }

    /** Nội dung email: ưu tiên dữ liệu hóa đơn; retry thì tổng hợp từ log. */
    private EmailService.InvoiceIssuedPayload buildInvoicePayload(
            Invoice invoice, PaymentReminderEmailLog log) {
        RentalContract contract = invoice != null
                ? invoice.getRentalContract()
                : log.getRentalContract();
        Long invoiceId = invoice != null ? invoice.getId() : resolveInvoiceId(log);
        BigDecimal total = invoice != null ? invoice.getTotalAmount() : null;
        LocalDate dueDate = invoice != null
                ? invoice.getDueDate().toLocalDate()
                : log.getDueDate().toLocalDate();
        return new EmailService.InvoiceIssuedPayload(
                contract.getRenter().getFullName(),
                contract.getRoom().getHostel().getName(),
                contract.getRoom().getName(),
                log.getBillingMonth(),
                log.getBillingYear(),
                total,
                dueDate,
                invoiceLink(invoiceId));
    }

    private Long resolveInvoiceId(PaymentReminderEmailLog log) {
        return invoiceRepository
                .findByRentalContract_IdAndBillingYearAndBillingMonth(
                        log.getRentalContract().getId(), log.getBillingYear(),
                        log.getBillingMonth())
                .map(Invoice::getId)
                .orElse(null);
    }

    private String invoiceLink(Long invoiceId) {
        return frontendBaseUrl + "/invoices/" + invoiceId;
    }

    private String truncate(String message) {
        if (message == null) {
            return null;
        }
        return message.length() <= 500 ? message : message.substring(0, 500);
    }

    /** Mã tham chiếu chuyển khoản hiển thị trên hóa đơn và email. */
    public static String paymentReference(Long invoiceId) {
        return REFERENCE_PREFIX + invoiceId;
    }
}
