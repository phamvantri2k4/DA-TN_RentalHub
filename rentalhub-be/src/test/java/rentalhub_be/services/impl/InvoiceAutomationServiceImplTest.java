package rentalhub_be.services.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import rentalhub_be.common.constant.InvoiceEmailStatus;
import rentalhub_be.common.constant.InvoiceEmailType;
import rentalhub_be.common.constant.InvoiceStatus;
import rentalhub_be.entities.Hostel;
import rentalhub_be.entities.Invoice;
import rentalhub_be.entities.PaymentReminderEmailLog;
import rentalhub_be.entities.RentalContract;
import rentalhub_be.entities.Room;
import rentalhub_be.entities.User;
import rentalhub_be.repository.InvoiceRepository;
import rentalhub_be.repository.PaymentReminderEmailLogRepository;
import rentalhub_be.repository.UtilityBillRepository;
import rentalhub_be.services.EmailService;
import rentalhub_be.services.InvoiceResolutionService;
import rentalhub_be.services.InvoiceService;

class InvoiceAutomationServiceImplTest {

    private static final Long CONTRACT_ID = 50L;
    private static final Long INVOICE_ID = 200L;
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 20);
    private static final Clock CLOCK =
            Clock.fixed(TODAY.atTime(9, 0).atZone(ZONE).toInstant(), ZONE);

    private InvoiceRepository invoiceRepository;
    private UtilityBillRepository utilityBillRepository;
    private PaymentReminderEmailLogRepository emailLogRepository;
    private InvoiceService invoiceService;
    private EmailService emailService;
    private ObjectProvider<InvoiceResolutionService> resolutionProvider;
    private InvoiceAutomationServiceImpl automationService;

    @BeforeEach
    void setUp() {
        invoiceRepository = org.mockito.Mockito.mock(InvoiceRepository.class);
        utilityBillRepository = org.mockito.Mockito.mock(UtilityBillRepository.class);
        emailLogRepository = org.mockito.Mockito.mock(PaymentReminderEmailLogRepository.class);
        invoiceService = org.mockito.Mockito.mock(InvoiceService.class);
        // Mặc định hóa đơn chưa có payment SUCCESS nào.
        when(invoiceService.paidAmountOf(any())).thenReturn(java.math.BigDecimal.ZERO);
        emailService = org.mockito.Mockito.mock(EmailService.class);
        @SuppressWarnings("unchecked")
        ObjectProvider<InvoiceResolutionService> provider =
                org.mockito.Mockito.mock(ObjectProvider.class);
        resolutionProvider = provider;
        automationService = new InvoiceAutomationServiceImpl(
                invoiceRepository, utilityBillRepository, emailLogRepository, invoiceService,
                resolutionProvider, emailService, CLOCK, 7, "http://localhost:4200",
                true, "0,3,7,15", 5);
    }

    @Test
    void remindRentersOfOverdueInvoices_sendsAndLogsSent() {
        Invoice invoice = overdueInvoice("renter@example.com");
        when(invoiceRepository.findByStatus(InvoiceStatus.OVERDUE)).thenReturn(List.of(invoice));
        when(emailLogRepository
                .findByRentalContract_IdAndBillingYearAndBillingMonthAndEmailType(
                        CONTRACT_ID, 2026, 11, InvoiceEmailType.RENTER_OVERDUE_REMINDER))
                .thenReturn(Optional.empty());

        int result = automationService.remindRentersOfOverdueInvoices(TODAY);

        assertEquals(1, result);
        verify(emailService).sendRenterOverdueReminderEmail(
                eq("renter@example.com"), any(EmailService.RenterOverdueReminderPayload.class));
        PaymentReminderEmailLog saved = capturedLog();
        assertEquals(InvoiceEmailStatus.SENT, saved.getEmailStatus());
        assertEquals(1, saved.getAttemptCount());
        assertEquals(InvoiceEmailType.RENTER_OVERDUE_REMINDER, saved.getEmailType());
        assertNull(saved.getFailureReason());
    }

    @Test
    void remindRentersOfOverdueInvoices_alreadySent_skips() {
        Invoice invoice = overdueInvoice("renter@example.com");
        when(invoiceRepository.findByStatus(InvoiceStatus.OVERDUE)).thenReturn(List.of(invoice));
        when(emailLogRepository
                .findByRentalContract_IdAndBillingYearAndBillingMonthAndEmailType(
                        CONTRACT_ID, 2026, 11, InvoiceEmailType.RENTER_OVERDUE_REMINDER))
                .thenReturn(Optional.of(log(InvoiceEmailStatus.SENT, 1)));

        int result = automationService.remindRentersOfOverdueInvoices(TODAY);

        assertEquals(0, result);
        verify(emailService, never()).sendRenterOverdueReminderEmail(anyString(), any());
    }

    @Test
    void remindRentersOfOverdueInvoices_failedWithinLimit_retries() {
        Invoice invoice = overdueInvoice("renter@example.com");
        when(invoiceRepository.findByStatus(InvoiceStatus.OVERDUE)).thenReturn(List.of(invoice));
        when(emailLogRepository
                .findByRentalContract_IdAndBillingYearAndBillingMonthAndEmailType(
                        CONTRACT_ID, 2026, 11, InvoiceEmailType.RENTER_OVERDUE_REMINDER))
                .thenReturn(Optional.of(log(InvoiceEmailStatus.FAILED, 1)));

        int result = automationService.remindRentersOfOverdueInvoices(TODAY);

        assertEquals(1, result);
        verify(emailService).sendRenterOverdueReminderEmail(
                eq("renter@example.com"), any(EmailService.RenterOverdueReminderPayload.class));
        assertEquals(2, capturedLog().getAttemptCount());
    }

    @Test
    void remindRentersOfOverdueInvoices_failedAttemptsExhausted_skips() {
        Invoice invoice = overdueInvoice("renter@example.com");
        when(invoiceRepository.findByStatus(InvoiceStatus.OVERDUE)).thenReturn(List.of(invoice));
        when(emailLogRepository
                .findByRentalContract_IdAndBillingYearAndBillingMonthAndEmailType(
                        CONTRACT_ID, 2026, 11, InvoiceEmailType.RENTER_OVERDUE_REMINDER))
                .thenReturn(Optional.of(log(InvoiceEmailStatus.FAILED, 5)));

        int result = automationService.remindRentersOfOverdueInvoices(TODAY);

        assertEquals(0, result);
        verify(emailService, never()).sendRenterOverdueReminderEmail(anyString(), any());
    }

    @Test
    void remindRentersOfOverdueInvoices_sentWithinInterval_skips() {
        Invoice invoice = overdueInvoice("renter@example.com");
        when(invoiceRepository.findByStatus(InvoiceStatus.OVERDUE)).thenReturn(List.of(invoice));
        // Đã gửi hôm nay: chưa tới kỳ nhắc định kỳ kế tiếp.
        when(emailLogRepository
                .findByRentalContract_IdAndBillingYearAndBillingMonthAndEmailType(
                        CONTRACT_ID, 2026, 11, InvoiceEmailType.RENTER_OVERDUE_REMINDER))
                .thenReturn(Optional.of(log(InvoiceEmailStatus.SENT, 1)));

        int result = automationService.remindRentersOfOverdueInvoices(TODAY);

        assertEquals(0, result);
        verify(emailService, never()).sendRenterOverdueReminderEmail(anyString(), any());
    }

    @Test
    void remindRentersOfOverdueInvoices_sentBeyondInterval_remindsAgain() {
        Invoice invoice = overdueInvoice("renter@example.com");
        when(invoiceRepository.findByStatus(InvoiceStatus.OVERDUE)).thenReturn(List.of(invoice));
        // Lần nhắc trước đã quá 8 ngày (> 7): tới kỳ nhắc lại.
        when(emailLogRepository
                .findByRentalContract_IdAndBillingYearAndBillingMonthAndEmailType(
                        CONTRACT_ID, 2026, 11, InvoiceEmailType.RENTER_OVERDUE_REMINDER))
                .thenReturn(Optional.of(log(InvoiceEmailStatus.SENT, 1,
                        LocalDateTime.now(CLOCK).minusDays(8))));

        int result = automationService.remindRentersOfOverdueInvoices(TODAY);

        assertEquals(1, result);
        verify(emailService).sendRenterOverdueReminderEmail(
                eq("renter@example.com"), any(EmailService.RenterOverdueReminderPayload.class));
        assertEquals(2, capturedLog().getAttemptCount());
    }

    @Test
    void remindRentersOfOverdueInvoices_missingRenterEmail_skips() {
        Invoice invoice = overdueInvoice("  ");
        when(invoiceRepository.findByStatus(InvoiceStatus.OVERDUE)).thenReturn(List.of(invoice));

        int result = automationService.remindRentersOfOverdueInvoices(TODAY);

        assertEquals(0, result);
        verify(emailService, never()).sendRenterOverdueReminderEmail(anyString(), any());
        verify(emailLogRepository, never()).save(any());
    }

    @Test
    void remindRentersOfOverdueInvoices_sendFailure_marksFailed() {
        Invoice invoice = overdueInvoice("renter@example.com");
        when(invoiceRepository.findByStatus(InvoiceStatus.OVERDUE)).thenReturn(List.of(invoice));
        when(emailLogRepository
                .findByRentalContract_IdAndBillingYearAndBillingMonthAndEmailType(
                        CONTRACT_ID, 2026, 11, InvoiceEmailType.RENTER_OVERDUE_REMINDER))
                .thenReturn(Optional.empty());
        org.mockito.Mockito.doThrow(new RuntimeException("smtp down"))
                .when(emailService)
                .sendRenterOverdueReminderEmail(anyString(), any());

        int result = automationService.remindRentersOfOverdueInvoices(TODAY);

        assertEquals(1, result);
        PaymentReminderEmailLog saved = capturedLog();
        assertEquals(InvoiceEmailStatus.FAILED, saved.getEmailStatus());
        assertEquals("smtp down", saved.getFailureReason());
    }

    @Test
    void notifyOwnersOfOverdueInvoices_noOverdue_returnsZero() {
        when(invoiceRepository.findByStatus(InvoiceStatus.OVERDUE)).thenReturn(List.of());

        int result = automationService.notifyOwnersOfOverdueInvoices(TODAY);

        assertEquals(0, result);
        verify(emailService, never()).sendOwnerOverdueInvoiceAlertEmail(anyString(), any());
    }

    @Test
    void notifyOwnersOfOverdueInvoices_disabled_skips() {
        InvoiceAutomationServiceImpl disabled = new InvoiceAutomationServiceImpl(
                invoiceRepository, utilityBillRepository, emailLogRepository, invoiceService,
                resolutionProvider, emailService, CLOCK, 7, "http://localhost:4200",
                false, "0,3,7,15", 5);

        int result = disabled.notifyOwnersOfOverdueInvoices(TODAY);

        assertEquals(0, result);
        verify(emailService, never()).sendOwnerOverdueInvoiceAlertEmail(anyString(), any());
    }

    @Test
    void notifyOwnersOfOverdueInvoices_overdue_sendsToOwnerAndLogsSent() {
        Invoice invoice = ownerInvoice(CONTRACT_ID, INVOICE_ID, InvoiceStatus.OVERDUE, TODAY,
                "Chủ trọ A", "owner@example.com", "Người thuê B", "renter@example.com");
        when(invoiceRepository.findByStatus(InvoiceStatus.OVERDUE)).thenReturn(List.of(invoice));
        stubOwnerAlertLog(CONTRACT_ID, 0, Optional.empty());

        int result = automationService.notifyOwnersOfOverdueInvoices(TODAY);

        assertEquals(1, result);
        verify(emailService).sendOwnerOverdueInvoiceAlertEmail(
                eq("owner@example.com"),
                argThat(payload -> payload.alertLevelDays() == 0
                        && "Người thuê B".equals(payload.renterName())
                        && "INV200".equals(payload.invoiceCode())));
        PaymentReminderEmailLog saved = capturedLog();
        assertEquals(InvoiceEmailStatus.SENT, saved.getEmailStatus());
        assertEquals(1, saved.getAttemptCount());
        assertEquals(InvoiceEmailType.ownerOverdueAlertType(0), saved.getEmailType());
        assertNull(saved.getFailureReason());
    }

    @Test
    void notifyOwnersOfOverdueInvoices_notOverdue_skips() {
        Invoice invoice = ownerInvoice(CONTRACT_ID, INVOICE_ID, InvoiceStatus.UNPAID, TODAY,
                "Chủ trọ A", "owner@example.com", "Người thuê B", "renter@example.com");
        when(invoiceRepository.findByStatus(InvoiceStatus.OVERDUE)).thenReturn(List.of(invoice));

        int result = automationService.notifyOwnersOfOverdueInvoices(TODAY);

        assertEquals(0, result);
        verify(emailService, never()).sendOwnerOverdueInvoiceAlertEmail(anyString(), any());
        verify(emailLogRepository, never()).save(any());
    }

    @Test
    void notifyOwnersOfOverdueInvoices_paid_skips() {
        Invoice invoice = ownerInvoice(CONTRACT_ID, INVOICE_ID, InvoiceStatus.PAID, TODAY,
                "Chủ trọ A", "owner@example.com", "Người thuê B", "renter@example.com");
        when(invoiceRepository.findByStatus(InvoiceStatus.OVERDUE)).thenReturn(List.of(invoice));

        int result = automationService.notifyOwnersOfOverdueInvoices(TODAY);

        assertEquals(0, result);
        verify(emailService, never()).sendOwnerOverdueInvoiceAlertEmail(anyString(), any());
        verify(emailLogRepository, never()).save(any());
    }

    @Test
    void notifyOwnersOfOverdueInvoices_cancelled_skips() {
        Invoice invoice = ownerInvoice(CONTRACT_ID, INVOICE_ID, InvoiceStatus.CANCELLED, TODAY,
                "Chủ trọ A", "owner@example.com", "Người thuê B", "renter@example.com");
        when(invoiceRepository.findByStatus(InvoiceStatus.OVERDUE)).thenReturn(List.of(invoice));

        int result = automationService.notifyOwnersOfOverdueInvoices(TODAY);

        assertEquals(0, result);
        verify(emailService, never()).sendOwnerOverdueInvoiceAlertEmail(anyString(), any());
        verify(emailLogRepository, never()).save(any());
    }

    @Test
    void notifyOwnersOfOverdueInvoices_missingOwnerEmail_skips() {
        Invoice invoice = ownerInvoice(CONTRACT_ID, INVOICE_ID, InvoiceStatus.OVERDUE, TODAY,
                "Chủ trọ A", "   ", "Người thuê B", "renter@example.com");
        when(invoiceRepository.findByStatus(InvoiceStatus.OVERDUE)).thenReturn(List.of(invoice));

        int result = automationService.notifyOwnersOfOverdueInvoices(TODAY);

        assertEquals(0, result);
        verify(emailService, never()).sendOwnerOverdueInvoiceAlertEmail(anyString(), any());
        verify(emailLogRepository, never()).save(any());
    }

    @Test
    void notifyOwnersOfOverdueInvoices_sendFailure_marksFailed() {
        Invoice invoice = ownerInvoice(CONTRACT_ID, INVOICE_ID, InvoiceStatus.OVERDUE, TODAY,
                "Chủ trọ A", "owner@example.com", "Người thuê B", "renter@example.com");
        when(invoiceRepository.findByStatus(InvoiceStatus.OVERDUE)).thenReturn(List.of(invoice));
        stubOwnerAlertLog(CONTRACT_ID, 0, Optional.empty());
        org.mockito.Mockito.doThrow(new RuntimeException("smtp down"))
                .when(emailService).sendOwnerOverdueInvoiceAlertEmail(anyString(), any());

        int result = automationService.notifyOwnersOfOverdueInvoices(TODAY);

        assertEquals(1, result);
        PaymentReminderEmailLog saved = capturedLog();
        assertEquals(InvoiceEmailStatus.FAILED, saved.getEmailStatus());
        assertEquals("smtp down", saved.getFailureReason());
    }

    @Test
    void notifyOwnersOfOverdueInvoices_sameLevelAlreadySent_skipsDuplicate() {
        Invoice invoice = ownerInvoice(CONTRACT_ID, INVOICE_ID, InvoiceStatus.OVERDUE, TODAY,
                "Chủ trọ A", "owner@example.com", "Người thuê B", "renter@example.com");
        when(invoiceRepository.findByStatus(InvoiceStatus.OVERDUE)).thenReturn(List.of(invoice));
        stubOwnerAlertLog(CONTRACT_ID, 0, Optional.of(log(InvoiceEmailStatus.SENT, 1)));

        int result = automationService.notifyOwnersOfOverdueInvoices(TODAY);

        assertEquals(0, result);
        verify(emailService, never()).sendOwnerOverdueInvoiceAlertEmail(anyString(), any());
        verify(emailLogRepository, never()).save(any());
    }

    @Test
    void notifyOwnersOfOverdueInvoices_failedWithinLimit_retries() {
        Invoice invoice = ownerInvoice(CONTRACT_ID, INVOICE_ID, InvoiceStatus.OVERDUE, TODAY,
                "Chủ trọ A", "owner@example.com", "Người thuê B", "renter@example.com");
        when(invoiceRepository.findByStatus(InvoiceStatus.OVERDUE)).thenReturn(List.of(invoice));
        stubOwnerAlertLog(CONTRACT_ID, 0, Optional.of(log(InvoiceEmailStatus.FAILED, 1)));

        int result = automationService.notifyOwnersOfOverdueInvoices(TODAY);

        assertEquals(1, result);
        assertEquals(2, capturedLog().getAttemptCount());
    }

    @Test
    void notifyOwnersOfOverdueInvoices_failedAttemptsExhausted_skips() {
        Invoice invoice = ownerInvoice(CONTRACT_ID, INVOICE_ID, InvoiceStatus.OVERDUE, TODAY,
                "Chủ trọ A", "owner@example.com", "Người thuê B", "renter@example.com");
        when(invoiceRepository.findByStatus(InvoiceStatus.OVERDUE)).thenReturn(List.of(invoice));
        stubOwnerAlertLog(CONTRACT_ID, 0, Optional.of(log(InvoiceEmailStatus.FAILED, 5)));

        int result = automationService.notifyOwnersOfOverdueInvoices(TODAY);

        assertEquals(0, result);
        verify(emailService, never()).sendOwnerOverdueInvoiceAlertEmail(anyString(), any());
    }

    @Test
    void notifyOwnersOfOverdueInvoices_threeDaysOverdue_sendsLevel3() {
        Invoice invoice = ownerInvoice(CONTRACT_ID, INVOICE_ID, InvoiceStatus.OVERDUE,
                LocalDate.of(2026, 11, 17), "Chủ trọ A", "owner@example.com",
                "Người thuê B", "renter@example.com");
        when(invoiceRepository.findByStatus(InvoiceStatus.OVERDUE)).thenReturn(List.of(invoice));
        stubOwnerAlertLog(CONTRACT_ID, 0, Optional.of(log(InvoiceEmailStatus.SENT, 1)));
        stubOwnerAlertLog(CONTRACT_ID, 3, Optional.empty());

        int result = automationService.notifyOwnersOfOverdueInvoices(TODAY);

        assertEquals(1, result);
        assertEquals(3, capturedOwnerPayload().alertLevelDays());
        assertEquals(InvoiceEmailType.ownerOverdueAlertType(3), capturedLog().getEmailType());
    }

    @Test
    void notifyOwnersOfOverdueInvoices_sevenDaysOverdue_sendsLevel7() {
        Invoice invoice = ownerInvoice(CONTRACT_ID, INVOICE_ID, InvoiceStatus.OVERDUE,
                LocalDate.of(2026, 11, 13), "Chủ trọ A", "owner@example.com",
                "Người thuê B", "renter@example.com");
        when(invoiceRepository.findByStatus(InvoiceStatus.OVERDUE)).thenReturn(List.of(invoice));
        stubOwnerAlertLog(CONTRACT_ID, 0, Optional.of(log(InvoiceEmailStatus.SENT, 1)));
        stubOwnerAlertLog(CONTRACT_ID, 3, Optional.of(log(InvoiceEmailStatus.SENT, 1)));
        stubOwnerAlertLog(CONTRACT_ID, 7, Optional.empty());

        int result = automationService.notifyOwnersOfOverdueInvoices(TODAY);

        assertEquals(1, result);
        assertEquals(7, capturedOwnerPayload().alertLevelDays());
        assertEquals(InvoiceEmailType.ownerOverdueAlertType(7), capturedLog().getEmailType());
    }

    @Test
    void notifyOwnersOfOverdueInvoices_fifteenDaysOverdue_sendsLevel15() {
        Invoice invoice = ownerInvoice(CONTRACT_ID, INVOICE_ID, InvoiceStatus.OVERDUE,
                LocalDate.of(2026, 11, 5), "Chủ trọ A", "owner@example.com",
                "Người thuê B", "renter@example.com");
        when(invoiceRepository.findByStatus(InvoiceStatus.OVERDUE)).thenReturn(List.of(invoice));
        stubOwnerAlertLog(CONTRACT_ID, 0, Optional.of(log(InvoiceEmailStatus.SENT, 1)));
        stubOwnerAlertLog(CONTRACT_ID, 3, Optional.of(log(InvoiceEmailStatus.SENT, 1)));
        stubOwnerAlertLog(CONTRACT_ID, 7, Optional.of(log(InvoiceEmailStatus.SENT, 1)));
        stubOwnerAlertLog(CONTRACT_ID, 15, Optional.empty());

        int result = automationService.notifyOwnersOfOverdueInvoices(TODAY);

        assertEquals(1, result);
        assertEquals(15, capturedOwnerPayload().alertLevelDays());
        assertEquals(InvoiceEmailType.ownerOverdueAlertType(15), capturedLog().getEmailType());
    }

    @Test
    void notifyOwnersOfOverdueInvoices_twoOwners_alertsEachOwnerOnly() {
        Long contractA = 51L;
        Long contractB = 52L;
        Invoice invoiceA = ownerInvoice(contractA, 201L, InvoiceStatus.OVERDUE, TODAY,
                "Chủ trọ A", "ownerA@example.com", "Người thuê A", "renterA@example.com");
        Invoice invoiceB = ownerInvoice(contractB, 202L, InvoiceStatus.OVERDUE, TODAY,
                "Chủ trọ B", "ownerB@example.com", "Người thuê B", "renterB@example.com");
        when(invoiceRepository.findByStatus(InvoiceStatus.OVERDUE))
                .thenReturn(List.of(invoiceA, invoiceB));
        stubOwnerAlertLog(contractA, 0, Optional.empty());
        stubOwnerAlertLog(contractB, 0, Optional.empty());

        int result = automationService.notifyOwnersOfOverdueInvoices(TODAY);

        assertEquals(2, result);
        verify(emailService, times(2)).sendOwnerOverdueInvoiceAlertEmail(anyString(), any());
        verify(emailService).sendOwnerOverdueInvoiceAlertEmail(
                eq("ownerA@example.com"),
                argThat(payload -> "Chủ trọ A".equals(payload.ownerName())
                        && "Người thuê A".equals(payload.renterName())));
        verify(emailService).sendOwnerOverdueInvoiceAlertEmail(
                eq("ownerB@example.com"),
                argThat(payload -> "Chủ trọ B".equals(payload.ownerName())
                        && "Người thuê B".equals(payload.renterName())));
        // Không gửi cho chủ trọ A thông tin hóa đơn của chủ trọ B.
        verify(emailService, never()).sendOwnerOverdueInvoiceAlertEmail(
                eq("ownerA@example.com"),
                argThat(payload -> "Người thuê B".equals(payload.renterName())));
    }

    @Test
    void lifecycle1_overdueInvoice_sendsAlertWithDebtFigures() {
        Invoice invoice = ownerInvoice(CONTRACT_ID, INVOICE_ID, InvoiceStatus.OVERDUE, TODAY,
                "Chủ trọ A", "owner@example.com", "Người thuê B", "renter@example.com");
        when(invoiceRepository.findByStatus(InvoiceStatus.OVERDUE)).thenReturn(List.of(invoice));
        stubOwnerAlertLog(CONTRACT_ID, 0, Optional.empty());

        int result = automationService.notifyOwnersOfOverdueInvoices(TODAY);

        assertEquals(1, result);
        EmailService.OwnerOverdueInvoiceAlertPayload payload = capturedOwnerPayload();
        assertEquals("Chủ trọ A", payload.ownerName());
        assertEquals("Người thuê B", payload.renterName());
        assertEquals("Phòng 101", payload.roomName());
        assertEquals("INV200", payload.invoiceCode());
        assertEquals(0, payload.totalAmount().compareTo(new BigDecimal("3325000")));
        assertEquals(0, payload.paidAmount().compareTo(BigDecimal.ZERO));
        assertEquals(0, payload.remainingAmount().compareTo(new BigDecimal("3325000")));
        assertEquals(TODAY, payload.dueDate());
        assertEquals(0L, payload.daysOverdue());
        assertEquals(0, payload.alertLevelDays());
        assertEquals("http://localhost:4200/invoices/200", payload.invoiceLink());
    }

    @Test
    void lifecycle2_schedulerRerun_doesNotResendOwnerAlert() {
        Invoice invoice = ownerInvoice(CONTRACT_ID, INVOICE_ID, InvoiceStatus.OVERDUE, TODAY,
                "Chủ trọ A", "owner@example.com", "Người thuê B", "renter@example.com");
        when(invoiceRepository.findByStatus(InvoiceStatus.OVERDUE)).thenReturn(List.of(invoice));
        stubOwnerAlertLog(CONTRACT_ID, 0, Optional.empty());

        assertEquals(1, automationService.notifyOwnersOfOverdueInvoices(TODAY));
        PaymentReminderEmailLog saved = capturedLog();
        assertEquals(InvoiceEmailStatus.SENT, saved.getEmailStatus());

        // Scheduler chạy lại: log mốc 0 đã SENT nên không gửi lại.
        clearInvocations(emailService, emailLogRepository);
        stubOwnerAlertLog(CONTRACT_ID, 0, Optional.of(saved));

        int rerun = automationService.notifyOwnersOfOverdueInvoices(TODAY);

        assertEquals(0, rerun);
        verify(emailService, never()).sendOwnerOverdueInvoiceAlertEmail(anyString(), any());
        verify(emailLogRepository, never()).save(any());
    }

    @Test
    void lifecycle3_failedOwnerAlert_retriedOnNextRun() {
        Invoice invoice = ownerInvoice(CONTRACT_ID, INVOICE_ID, InvoiceStatus.OVERDUE, TODAY,
                "Chủ trọ A", "owner@example.com", "Người thuê B", "renter@example.com");
        when(invoiceRepository.findByStatus(InvoiceStatus.OVERDUE)).thenReturn(List.of(invoice));
        stubOwnerAlertLog(CONTRACT_ID, 0, Optional.empty());
        // Lần gửi đầu thất bại, lần kế tiếp (scheduler sau) thành công.
        org.mockito.Mockito.doThrow(new RuntimeException("smtp down"))
                .doNothing()
                .when(emailService).sendOwnerOverdueInvoiceAlertEmail(anyString(), any());

        int firstRun = automationService.notifyOwnersOfOverdueInvoices(TODAY);

        assertEquals(1, firstRun);
        PaymentReminderEmailLog failed = capturedLog();
        assertEquals(InvoiceEmailStatus.FAILED, failed.getEmailStatus());
        assertEquals(1, failed.getAttemptCount());
        assertEquals("smtp down", failed.getFailureReason());

        clearInvocations(emailService, emailLogRepository);
        stubOwnerAlertLog(CONTRACT_ID, 0, Optional.of(failed));

        int secondRun = automationService.notifyOwnersOfOverdueInvoices(TODAY);

        assertEquals(1, secondRun);
        PaymentReminderEmailLog retried = capturedLog();
        assertEquals(InvoiceEmailStatus.SENT, retried.getEmailStatus());
        assertEquals(2, retried.getAttemptCount());
        assertNull(retried.getFailureReason());
    }

    @Test
    void lifecycle4_paidInvoice_noFurtherOwnerAlerts() {
        Invoice invoice = ownerInvoice(CONTRACT_ID, INVOICE_ID, InvoiceStatus.OVERDUE, TODAY,
                "Chủ trọ A", "owner@example.com", "Người thuê B", "renter@example.com");
        when(invoiceRepository.findByStatus(InvoiceStatus.OVERDUE)).thenReturn(List.of(invoice));
        // Đã từng gửi cảnh báo mốc 0 trước khi hóa đơn được thanh toán.
        stubOwnerAlertLog(CONTRACT_ID, 0, Optional.of(log(InvoiceEmailStatus.SENT, 1)));

        // Chủ trọ đánh dấu hóa đơn đã thanh toán.
        invoice.setStatus(InvoiceStatus.PAID);

        int result = automationService.notifyOwnersOfOverdueInvoices(TODAY);

        assertEquals(0, result);
        verify(emailService, never()).sendOwnerOverdueInvoiceAlertEmail(anyString(), any());
        verify(emailLogRepository, never()).save(any());
    }

    private void stubOwnerAlertLog(
            Long contractId, int level, Optional<PaymentReminderEmailLog> log) {
        when(emailLogRepository
                .findByRentalContract_IdAndBillingYearAndBillingMonthAndEmailType(
                        contractId, 2026, 11, InvoiceEmailType.ownerOverdueAlertType(level)))
                .thenReturn(log);
    }

    private EmailService.OwnerOverdueInvoiceAlertPayload capturedOwnerPayload() {
        ArgumentCaptor<EmailService.OwnerOverdueInvoiceAlertPayload> captor =
                ArgumentCaptor.forClass(EmailService.OwnerOverdueInvoiceAlertPayload.class);
        verify(emailService).sendOwnerOverdueInvoiceAlertEmail(anyString(), captor.capture());
        return captor.getValue();
    }

    private Invoice ownerInvoice(
            Long contractId, Long invoiceId, String status, LocalDate dueDate,
            String ownerName, String ownerEmail, String renterName, String renterEmail) {
        User owner = new User();
        owner.setId(contractId + 100);
        owner.setFullName(ownerName);
        owner.setEmail(ownerEmail);
        User renter = new User();
        renter.setId(contractId + 200);
        renter.setFullName(renterName);
        renter.setEmail(renterEmail);
        Hostel hostel = new Hostel();
        hostel.setId(contractId + 300);
        hostel.setName("Nhà trọ An");
        hostel.setOwner(owner);
        Room room = new Room();
        room.setId(contractId + 400);
        room.setName("Phòng 101");
        room.setHostel(hostel);
        RentalContract contract = new RentalContract();
        contract.setId(contractId);
        contract.setOwner(owner);
        contract.setRenter(renter);
        contract.setRoom(room);
        Invoice invoice = new Invoice();
        invoice.setId(invoiceId);
        invoice.setRentalContract(contract);
        invoice.setBillingMonth(11);
        invoice.setBillingYear(2026);
        invoice.setStatus(status);
        invoice.setTotalAmount(new BigDecimal("3325000"));
        invoice.setDueDate(dueDate.atStartOfDay());
        return invoice;
    }

    private PaymentReminderEmailLog capturedLog() {
        ArgumentCaptor<PaymentReminderEmailLog> captor =
                ArgumentCaptor.forClass(PaymentReminderEmailLog.class);
        verify(emailLogRepository).save(captor.capture());
        return captor.getValue();
    }

    private PaymentReminderEmailLog log(String status, int attempts) {
        return log(status, attempts, LocalDateTime.now(CLOCK));
    }

    private PaymentReminderEmailLog log(String status, int attempts, LocalDateTime lastAttemptAt) {
        PaymentReminderEmailLog log = new PaymentReminderEmailLog();
        log.setEmailStatus(status);
        log.setAttemptCount(attempts);
        log.setLastAttemptAt(lastAttemptAt);
        return log;
    }

    private Invoice overdueInvoice(String renterEmail) {
        User owner = new User();
        owner.setId(1L);
        owner.setFullName("Chủ trọ A");
        owner.setEmail("owner@example.com");
        User renter = new User();
        renter.setId(2L);
        renter.setFullName("Người thuê B");
        renter.setEmail(renterEmail);
        Hostel hostel = new Hostel();
        hostel.setId(5L);
        hostel.setName("Nhà trọ An");
        hostel.setOwner(owner);
        Room room = new Room();
        room.setId(9L);
        room.setName("Phòng 101");
        room.setHostel(hostel);
        RentalContract contract = new RentalContract();
        contract.setId(CONTRACT_ID);
        contract.setOwner(owner);
        contract.setRenter(renter);
        contract.setRoom(room);
        Invoice invoice = new Invoice();
        invoice.setId(INVOICE_ID);
        invoice.setRentalContract(contract);
        invoice.setBillingMonth(11);
        invoice.setBillingYear(2026);
        invoice.setStatus(InvoiceStatus.OVERDUE);
        invoice.setTotalAmount(new BigDecimal("3325000"));
        invoice.setDueDate(LocalDateTime.of(2026, 11, 15, 0, 0));
        return invoice;
    }
}
