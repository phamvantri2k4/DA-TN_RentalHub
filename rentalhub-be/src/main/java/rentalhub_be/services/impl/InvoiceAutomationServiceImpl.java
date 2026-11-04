package rentalhub_be.services.impl;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rentalhub_be.common.constant.InvoiceEmailStatus;
import rentalhub_be.common.constant.InvoiceEmailType;
import rentalhub_be.common.constant.InvoiceStatus;
import rentalhub_be.common.util.InvoiceDueDateCalculator;
import rentalhub_be.entities.Invoice;
import rentalhub_be.entities.PaymentReminderEmailLog;
import rentalhub_be.entities.RentalContract;
import rentalhub_be.entities.UtilityBill;
import rentalhub_be.repository.InvoiceRepository;
import rentalhub_be.repository.PaymentReminderEmailLogRepository;
import rentalhub_be.repository.UtilityBillRepository;
import rentalhub_be.services.EmailService;
import rentalhub_be.services.InvoiceAutomationService;
import rentalhub_be.services.InvoiceResolutionService;
import rentalhub_be.services.InvoiceService;

/**
 * Tự động hóa hằng ngày: tạo hóa đơn đúng hạn cho hợp đồng ACTIVE, nhắc chủ
 * trọ ghi điện nước trước hạn 3 ngày, chuyển OVERDUE, phát hành kỳ cuối của
 * hợp đồng đã kết thúc. Mỗi mục chạy trong try/catch ở scheduler nên lỗi một
 * hợp đồng không dừng phần còn lại.
 */
@Service
public class InvoiceAutomationServiceImpl implements InvoiceAutomationService {

    private static final Logger logger = LoggerFactory.getLogger(InvoiceAutomationServiceImpl.class);
    private static final int REMINDER_DAYS_BEFORE_DUE = 3;
    private static final int MAX_REMINDER_ATTEMPTS = 5;
    private static final DateTimeFormatter DUE_DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final InvoiceRepository invoiceRepository;
    private final UtilityBillRepository utilityBillRepository;
    private final PaymentReminderEmailLogRepository emailLogRepository;
    private final InvoiceService invoiceService;
    private final ObjectProvider<InvoiceResolutionService> resolutionServiceProvider;
    private final EmailService emailService;
    private final Clock clock;
    private final String frontendBaseUrl;

    public InvoiceAutomationServiceImpl(
            InvoiceRepository invoiceRepository,
            UtilityBillRepository utilityBillRepository,
            PaymentReminderEmailLogRepository emailLogRepository,
            InvoiceService invoiceService,
            ObjectProvider<InvoiceResolutionService> resolutionServiceProvider,
            EmailService emailService,
            Clock clock,
            @Value("${app.frontend.base-url:http://localhost:4200}") String frontendBaseUrl) {
        this.invoiceRepository = invoiceRepository;
        this.utilityBillRepository = utilityBillRepository;
        this.emailLogRepository = emailLogRepository;
        this.invoiceService = invoiceService;
        this.resolutionServiceProvider = resolutionServiceProvider;
        this.emailService = emailService;
        this.clock = clock;
        this.frontendBaseUrl = frontendBaseUrl;
    }

    @Override
    @Transactional
    public void ensureInvoiceForPeriod(
            RentalContract contract, int periodYear, int periodMonth, LocalDate today) {
        YearMonth period = YearMonth.of(periodYear, periodMonth);
        YearMonth currentMonth = YearMonth.from(today);
        YearMonth startMonth = YearMonth.from(contract.getStartDate());
        if (today.isBefore(contract.getStartDate().toLocalDate())
                || period.isBefore(startMonth)
                || period.isAfter(currentMonth)
                || (contract.getEndDate() != null
                        && period.isAfter(YearMonth.from(contract.getEndDate())))) {
            return;
        }
        LocalDate dueDate = InvoiceDueDateCalculator.calculate(
                contract.getPaymentDueDay(), contract.getStartDate(),
                periodYear, periodMonth)
                .dueDate();
        if (today.isBefore(dueDate)) {
            // Chưa đến hạn: scheduler không lập trước hạn.
            return;
        }
        if (invoiceRepository.existsByRentalContract_IdAndBillingYearAndBillingMonth(
                contract.getId(), periodYear, periodMonth)) {
            // Chạy lặp: kỳ đã có hóa đơn, không tạo bản ghi thứ hai.
            return;
        }
        invoiceService.createInvoiceForContract(contract, periodYear, periodMonth, null);
        logger.info("[InvoiceAutomation] Đã tự tạo hóa đơn hợp đồng {} kỳ {}/{}.",
                contract.getId(), periodMonth, periodYear);
    }

    @Override
    @Transactional
    public void remindOwnerIfNeeded(
            RentalContract contract, int periodYear, int periodMonth, LocalDate today) {
        Optional<UtilityBill> utilityBill = utilityBillRepository
                .findByRoom_IdAndPeriodYearAndPeriodMonth(
                        contract.getRoom().getId(), periodYear, periodMonth);
        boolean utilitiesMissing = utilityBill.isEmpty();
        boolean zeroUnconfirmed = utilityBill.isPresent()
                && utilityBill.get().getTotalAmount().compareTo(BigDecimal.ZERO) == 0
                && !utilityBill.get().isNoChargeConfirmed();

        LocalDate dueDate = InvoiceDueDateCalculator.calculate(
                contract.getPaymentDueDay(), contract.getStartDate(),
                periodYear, periodMonth)
                .dueDate();
        if (today.isBefore(dueDate.minusDays(REMINDER_DAYS_BEFORE_DUE))
                || today.isAfter(dueDate)) {
            return;
        }

        if (!utilitiesMissing && !zeroUnconfirmed) {
            // Đã có điện nước hợp lệ: không nhắc; log chờ thì chuyển SKIPPED.
            skipPendingReminder(contract, periodYear, periodMonth);
            return;
        }

        Optional<PaymentReminderEmailLog> existingLog = emailLogRepository
                .findByRentalContract_IdAndBillingYearAndBillingMonthAndEmailType(
                        contract.getId(), periodYear, periodMonth,
                        InvoiceEmailType.OWNER_UTILITY_REMINDER);
        if (existingLog.isPresent()) {
            PaymentReminderEmailLog log = existingLog.get();
            if (!InvoiceEmailStatus.FAILED.equals(log.getEmailStatus())
                    || log.getAttemptCount() >= MAX_REMINDER_ATTEMPTS) {
                // Đã nhắc hoặc hết lượt retry: không tạo log thứ hai.
                return;
            }
        }

        String ownerEmail = contract.getOwner().getEmail();
        if (ownerEmail == null || ownerEmail.isBlank()) {
            logger.warn("[InvoiceAutomation] Hợp đồng {} không có email chủ trọ, bỏ qua nhắc.",
                    contract.getId());
            return;
        }

        sendReminder(contract, periodYear, periodMonth, dueDate, ownerEmail, existingLog);
    }

    private void sendReminder(
            RentalContract contract, int periodYear, int periodMonth, LocalDate dueDate,
            String ownerEmail, Optional<PaymentReminderEmailLog> existingLog) {
        PaymentReminderEmailLog log = existingLog.orElseGet(() -> {
            PaymentReminderEmailLog created = new PaymentReminderEmailLog();
            created.setRentalContract(contract);
            created.setBillingMonth(periodMonth);
            created.setBillingYear(periodYear);
            created.setRecipientEmail(ownerEmail);
            created.setEmailType(InvoiceEmailType.OWNER_UTILITY_REMINDER);
            created.setDueDate(dueDate.atStartOfDay());
            created.setEmailStatus(InvoiceEmailStatus.PENDING);
            created.setAttemptCount(0);
            return created;
        });
        LocalDateTime now = LocalDateTime.now(clock);
        try {
            emailService.sendOwnerUtilityReminderEmail(ownerEmail,
                    new EmailService.OwnerUtilityReminderPayload(
                            contract.getOwner().getFullName(),
                            contract.getRoom().getHostel().getName(),
                            contract.getRoom().getName(),
                            periodMonth,
                            periodYear,
                            dueDate.format(DUE_DATE_FORMAT),
                            roomLink(contract.getRoom().getId())));
            log.setEmailStatus(InvoiceEmailStatus.SENT);
            log.setAttemptCount(log.getAttemptCount() + 1);
            log.setSentAt(now);
            log.setLastAttemptAt(now);
            log.setFailureReason(null);
        } catch (RuntimeException exception) {
            log.setEmailStatus(InvoiceEmailStatus.FAILED);
            log.setAttemptCount(log.getAttemptCount() + 1);
            log.setLastAttemptAt(now);
            log.setFailureReason(truncate(exception.getMessage()));
            logger.error("[InvoiceAutomation] Gửi nhắc chủ trọ hợp đồng {} lỗi.",
                    contract.getId(), exception);
        }
        emailLogRepository.save(log);
    }

    private void skipPendingReminder(
            RentalContract contract, int periodYear, int periodMonth) {
        emailLogRepository
                .findByRentalContract_IdAndBillingYearAndBillingMonthAndEmailType(
                        contract.getId(), periodYear, periodMonth,
                        InvoiceEmailType.OWNER_UTILITY_REMINDER)
                .filter(log -> InvoiceEmailStatus.PENDING.equals(log.getEmailStatus())
                        || InvoiceEmailStatus.FAILED.equals(log.getEmailStatus()))
                .ifPresent(log -> {
                    log.setEmailStatus(InvoiceEmailStatus.SKIPPED);
                    emailLogRepository.save(log);
                });
    }

    @Override
    @Transactional
    public int transitionOverdueInvoices(LocalDate today) {
        List<Invoice> overdueCandidates = invoiceRepository
                .findByStatusAndDueDateBefore(InvoiceStatus.UNPAID, today.atStartOfDay());
        for (Invoice invoice : overdueCandidates) {
            invoice.setStatus(InvoiceStatus.OVERDUE);
            invoice.setUpdatedAt(LocalDateTime.now(clock));
        }
        if (!overdueCandidates.isEmpty()) {
            invoiceRepository.saveAll(overdueCandidates);
            logger.info("[InvoiceAutomation] Đã chuyển {} hóa đơn sang OVERDUE.",
                    overdueCandidates.size());
        }
        return overdueCandidates.size();
    }

    @Override
    @Transactional
    public int resolvePendingInvoicesForEndedContracts(LocalDateTime now) {
        // Job hằng ngày quét mọi hóa đơn PENDING_UTILITY: hợp đồng đã kết thúc
        // cũng được thử giải quyết nếu điện nước đã được lưu/xác nhận.
        List<Invoice> pendingInvoices =
                invoiceRepository.findByStatus(InvoiceStatus.PENDING_UTILITY);
        InvoiceResolutionService resolution = resolutionServiceProvider.getObject();
        int resolved = 0;
        for (Invoice invoice : pendingInvoices) {
            RentalContract contract = invoice.getRentalContract();
            try {
                Invoice result = resolution.resolvePendingForEndedContract(invoice, contract);
                if (result != null && !InvoiceStatus.PENDING_UTILITY.equals(result.getStatus())) {
                    resolved++;
                }
            } catch (RuntimeException exception) {
                logger.error("[InvoiceAutomation] Giải quyết hóa đơn {} lỗi.",
                        invoice.getId(), exception);
            }
        }
        return resolved;
    }

    private String roomLink(Long roomId) {
        return frontendBaseUrl + "/owner/rooms/" + roomId;
    }

    private String truncate(String message) {
        if (message == null) {
            return null;
        }
        return message.length() <= 500 ? message : message.substring(0, 500);
    }
}
