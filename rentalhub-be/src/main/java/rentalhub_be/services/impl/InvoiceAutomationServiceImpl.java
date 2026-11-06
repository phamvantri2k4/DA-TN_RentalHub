package rentalhub_be.services.impl;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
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
import rentalhub_be.common.util.InvoiceReference;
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
 * trọ ghi điện nước trước hạn 3 ngày, chuyển OVERDUE, nhắc người thuê thanh
 * toán hóa đơn quá hạn, cảnh báo chủ trọ công nợ quá hạn, phát hành kỳ cuối
 * của hợp đồng đã kết thúc. Mỗi mục chạy trong try/catch ở scheduler nên lỗi
 * một hợp đồng không dừng phần còn lại.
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
    private final int renterReminderIntervalDays;
    private final String frontendBaseUrl;
    private final boolean ownerAlertEnabled;
    private final List<Integer> ownerAlertLevels;
    private final int ownerAlertMaxAttempts;

    public InvoiceAutomationServiceImpl(
            InvoiceRepository invoiceRepository,
            UtilityBillRepository utilityBillRepository,
            PaymentReminderEmailLogRepository emailLogRepository,
            InvoiceService invoiceService,
            ObjectProvider<InvoiceResolutionService> resolutionServiceProvider,
            EmailService emailService,
            Clock clock,
            @Value("${app.invoice.renter-reminder-interval-days:7}") int renterReminderIntervalDays,
            @Value("${app.frontend.base-url:http://localhost:4200}") String frontendBaseUrl,
            @Value("${app.invoice.owner-alert-enabled:true}") boolean ownerAlertEnabled,
            @Value("${app.invoice.owner-alert-levels:0,3,7,15}") String ownerAlertLevels,
            @Value("${app.invoice.owner-alert-max-attempts:5}") int ownerAlertMaxAttempts) {
        this.invoiceRepository = invoiceRepository;
        this.utilityBillRepository = utilityBillRepository;
        this.emailLogRepository = emailLogRepository;
        this.invoiceService = invoiceService;
        this.resolutionServiceProvider = resolutionServiceProvider;
        this.emailService = emailService;
        this.clock = clock;
        this.renterReminderIntervalDays = renterReminderIntervalDays;
        this.frontendBaseUrl = frontendBaseUrl;
        this.ownerAlertEnabled = ownerAlertEnabled;
        this.ownerAlertLevels = parseAlertLevels(ownerAlertLevels);
        this.ownerAlertMaxAttempts = ownerAlertMaxAttempts;
    }

    /** Đọc danh sách mốc cảnh báo (ngày) từ cấu hình; bỏ giá trị trống/âm, sắp tăng dần. */
    private static List<Integer> parseAlertLevels(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return java.util.Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .map(Integer::valueOf)
                .filter(level -> level >= 0)
                .distinct()
                .sorted()
                .toList();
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
    public int remindRentersOfOverdueInvoices(LocalDate today) {
        List<Invoice> overdueInvoices = invoiceRepository.findByStatus(InvoiceStatus.OVERDUE);
        int reminded = 0;
        for (Invoice invoice : overdueInvoices) {
            try {
                if (remindRenterIfNeeded(invoice)) {
                    reminded++;
                }
            } catch (RuntimeException exception) {
                logger.error("[InvoiceAutomation] Nhắc người thuê hóa đơn {} lỗi.",
                        invoice.getId(), exception);
            }
        }
        if (reminded > 0) {
            logger.info("[InvoiceAutomation] Đã nhắc {} lượt thanh toán quá hạn cho người thuê.",
                    reminded);
        }
        return reminded;
    }

    /**
     * Gửi nhắc quá hạn cho người thuê nếu chưa gửi hoặc lần trước thất bại còn
     * lượt. Trả {@code true} khi thực sự gửi (kể cả lỗi mạng).
     */
    private boolean remindRenterIfNeeded(Invoice invoice) {
        RentalContract contract = invoice.getRentalContract();
        Optional<PaymentReminderEmailLog> existingLog = emailLogRepository
                .findByRentalContract_IdAndBillingYearAndBillingMonthAndEmailType(
                        contract.getId(), invoice.getBillingYear(), invoice.getBillingMonth(),
                        InvoiceEmailType.RENTER_OVERDUE_REMINDER);
        if (existingLog.isPresent() && !shouldRemindAgain(existingLog.get())) {
            return false;
        }

        String renterEmail = contract.getRenter().getEmail();
        if (renterEmail == null || renterEmail.isBlank()) {
            logger.warn("[InvoiceAutomation] Hợp đồng {} không có email người thuê, bỏ qua nhắc.",
                    contract.getId());
            return false;
        }

        sendRenterOverdueReminder(invoice, contract, renterEmail, existingLog);
        return true;
    }

    /**
     * Quyết định gửi lại khi log đã có: lần trước FAILED thì thử lại, đã SENT
     * thì chờ tới kỳ nhắc định kỳ kế tiếp. Dừng khi đã đủ số lần nhắc.
     */
    private boolean shouldRemindAgain(PaymentReminderEmailLog log) {
        if (log.getAttemptCount() >= MAX_REMINDER_ATTEMPTS) {
            return false;
        }
        if (InvoiceEmailStatus.FAILED.equals(log.getEmailStatus())) {
            return true;
        }
        if (!InvoiceEmailStatus.SENT.equals(log.getEmailStatus())) {
            // PENDING/SENDING: đang xử lý, tránh gửi trùng.
            return false;
        }
        LocalDateTime last = log.getLastAttemptAt();
        return last == null
                || !last.isAfter(LocalDateTime.now(clock)
                        .minusDays(renterReminderIntervalDays));
    }

    private void sendRenterOverdueReminder(
            Invoice invoice, RentalContract contract, String renterEmail,
            Optional<PaymentReminderEmailLog> existingLog) {
        PaymentReminderEmailLog log = existingLog.orElseGet(() -> {
            PaymentReminderEmailLog created = new PaymentReminderEmailLog();
            created.setRentalContract(contract);
            created.setBillingMonth(invoice.getBillingMonth());
            created.setBillingYear(invoice.getBillingYear());
            created.setRecipientEmail(renterEmail);
            created.setEmailType(InvoiceEmailType.RENTER_OVERDUE_REMINDER);
            created.setDueDate(invoice.getDueDate());
            created.setEmailStatus(InvoiceEmailStatus.PENDING);
            created.setAttemptCount(0);
            return created;
        });
        LocalDateTime now = LocalDateTime.now(clock);
        try {
            emailService.sendRenterOverdueReminderEmail(renterEmail,
                    new EmailService.RenterOverdueReminderPayload(
                            contract.getRenter().getFullName(),
                            contract.getRoom().getHostel().getName(),
                            contract.getRoom().getName(),
                            invoice.getBillingMonth(),
                            invoice.getBillingYear(),
                            invoice.getTotalAmount(),
                            invoice.getDueDate().toLocalDate(),
                            invoiceLink(invoice.getId())));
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
            logger.error("[InvoiceAutomation] Gửi nhắc người thuê hóa đơn {} lỗi.",
                    invoice.getId(), exception);
        }
        emailLogRepository.save(log);
    }

    @Override
    @Transactional
    public int notifyOwnersOfOverdueInvoices(LocalDate today) {
        if (!ownerAlertEnabled || ownerAlertLevels.isEmpty()) {
            return 0;
        }
        List<Invoice> overdueInvoices = invoiceRepository.findByStatus(InvoiceStatus.OVERDUE);
        int processed = 0;
        for (Invoice invoice : overdueInvoices) {
            try {
                processed += notifyOwnerForInvoice(invoice, today);
            } catch (RuntimeException exception) {
                logger.error("[InvoiceAutomation] Cảnh báo chủ trọ hóa đơn {} lỗi.",
                        invoice.getId(), exception);
            }
        }
        if (processed > 0) {
            logger.info("[InvoiceAutomation] Đã gửi {} email cảnh báo công nợ cho chủ trọ.",
                    processed);
        }
        return processed;
    }

    /**
     * Gửi cảnh báo cho chủ trọ của hóa đơn theo từng mốc quá hạn đã tới. Chỉ áp
     * dụng cho hóa đơn OVERDUE; các mốc tăng dần nên chỉ gửi những mốc chưa gửi.
     */
    private int notifyOwnerForInvoice(Invoice invoice, LocalDate today) {
        if (!InvoiceStatus.OVERDUE.equals(invoice.getStatus())) {
            // BR-04: không cảnh báo hóa đơn chưa đến hạn / đã thanh toán / đã huỷ.
            return 0;
        }
        RentalContract contract = invoice.getRentalContract();
        long daysOverdue = ChronoUnit.DAYS.between(invoice.getDueDate().toLocalDate(), today);
        if (daysOverdue < 0) {
            return 0;
        }
        String ownerEmail = contract.getOwner().getEmail();
        if (ownerEmail == null || ownerEmail.isBlank()) {
            logger.warn("[InvoiceAutomation] Hợp đồng {} không có email chủ trọ, bỏ qua cảnh báo.",
                    contract.getId());
            return 0;
        }

        int processed = 0;
        for (int level : ownerAlertLevels) {
            if (daysOverdue < level) {
                break;
            }
            if (sendOwnerAlertIfNeeded(invoice, ownerEmail, level, daysOverdue)) {
                processed++;
            }
        }
        return processed;
    }

    /** Gửi cảnh báo một mốc nếu chưa gửi hoặc lần trước FAILED còn lượt thử lại. */
    private boolean sendOwnerAlertIfNeeded(
            Invoice invoice, String ownerEmail, int level, long daysOverdue) {
        RentalContract contract = invoice.getRentalContract();
        Optional<PaymentReminderEmailLog> existingLog = emailLogRepository
                .findByRentalContract_IdAndBillingYearAndBillingMonthAndEmailType(
                        contract.getId(), invoice.getBillingYear(), invoice.getBillingMonth(),
                        InvoiceEmailType.ownerOverdueAlertType(level));
        if (existingLog.isPresent() && !shouldRetryOwnerAlert(existingLog.get())) {
            return false;
        }
        sendOwnerAlert(invoice, ownerEmail, level, daysOverdue, existingLog);
        return true;
    }

    /**
     * Đã SENT thì không gửi lại cùng mốc; FAILED còn lượt thì thử lại; đang xử lý
     * (PENDING/SENDING) thì bỏ qua để tránh gửi trùng.
     */
    private boolean shouldRetryOwnerAlert(PaymentReminderEmailLog log) {
        if (InvoiceEmailStatus.FAILED.equals(log.getEmailStatus())) {
            return log.getAttemptCount() < ownerAlertMaxAttempts;
        }
        return false;
    }

    private void sendOwnerAlert(
            Invoice invoice, String ownerEmail, int level, long daysOverdue,
            Optional<PaymentReminderEmailLog> existingLog) {
        RentalContract contract = invoice.getRentalContract();
        PaymentReminderEmailLog log = existingLog.orElseGet(() -> {
            PaymentReminderEmailLog created = new PaymentReminderEmailLog();
            created.setRentalContract(contract);
            created.setBillingMonth(invoice.getBillingMonth());
            created.setBillingYear(invoice.getBillingYear());
            created.setRecipientEmail(ownerEmail);
            created.setEmailType(InvoiceEmailType.ownerOverdueAlertType(level));
            created.setDueDate(invoice.getDueDate());
            created.setEmailStatus(InvoiceEmailStatus.PENDING);
            created.setAttemptCount(0);
            return created;
        });
        LocalDateTime now = LocalDateTime.now(clock);
        BigDecimal total = invoice.getTotalAmount() != null
                ? invoice.getTotalAmount() : BigDecimal.ZERO;
        // Đã nhận = tổng các payment SUCCESS của hóa đơn (thanh toán một phần
        // nhiều lần); remaining = total - paid, không âm.
        BigDecimal paid = invoiceService.paidAmountOf(invoice);
        if (InvoiceStatus.PAID.equals(invoice.getStatus())) {
            paid = total;
        }
        BigDecimal remaining = total.subtract(paid).max(BigDecimal.ZERO);
        try {
            emailService.sendOwnerOverdueInvoiceAlertEmail(ownerEmail,
                    new EmailService.OwnerOverdueInvoiceAlertPayload(
                            contract.getOwner().getFullName(),
                            contract.getRenter().getFullName(),
                            contract.getRoom().getHostel().getName(),
                            contract.getRoom().getName(),
                            InvoiceReference.paymentReference(invoice.getId()),
                            invoice.getBillingMonth(),
                            invoice.getBillingYear(),
                            total,
                            paid,
                            remaining,
                            invoice.getDueDate().toLocalDate(),
                            daysOverdue,
                            level,
                            invoiceLink(invoice.getId())));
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
            logger.error("[InvoiceAutomation] Gửi cảnh báo chủ trọ hợp đồng {} mốc {} ngày lỗi.",
                    contract.getId(), level, exception);
        }
        emailLogRepository.save(log);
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

    private String invoiceLink(Long invoiceId) {
        return frontendBaseUrl + "/invoices/" + invoiceId;
    }

    private String truncate(String message) {
        if (message == null) {
            return null;
        }
        return message.length() <= 500 ? message : message.substring(0, 500);
    }
}
