package rentalhub_be.services.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import rentalhub_be.common.constant.InvoiceStatus;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.dto.invoices.RecordPaymentRequest;
import rentalhub_be.dto.sepay.SePayTransaction;
import rentalhub_be.entities.Hostel;
import rentalhub_be.entities.Invoice;
import rentalhub_be.entities.RentalContract;
import rentalhub_be.entities.Room;
import rentalhub_be.entities.User;
import rentalhub_be.repository.InvoiceRepository;
import rentalhub_be.services.InvoiceService;
import rentalhub_be.services.UserBankAccountService;

class SePayPaymentServiceImplTest {

    private static final Long OWNER_ID = 1L;
    private static final Long RENTER_ID = 2L;
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final Clock CLOCK = Clock.fixed(
            LocalDateTime.of(2026, 11, 20, 9, 0).atZone(ZONE).toInstant(), ZONE);

    private InvoiceService invoiceService;
    private InvoiceRepository invoiceRepository;
    private UserBankAccountService userBankAccountService;
    private SePayPaymentServiceImpl sePayService;

    @BeforeEach
    void setUp() {
        invoiceService = org.mockito.Mockito.mock(InvoiceService.class);
        invoiceRepository = org.mockito.Mockito.mock(InvoiceRepository.class);
        userBankAccountService = org.mockito.Mockito.mock(UserBankAccountService.class);
        sePayService = new SePayPaymentServiceImpl(
                invoiceService, invoiceRepository, userBankAccountService,
                "", "https://my.sepay.vn/userapi/transactions/list?limit=100",
                false);
    }

    private Invoice invoice(Long id, String status, BigDecimal total) {
        User owner = new User();
        owner.setId(OWNER_ID);
        owner.setFullName("Chủ trọ A");
        User renter = new User();
        renter.setId(RENTER_ID);
        renter.setFullName("Người thuê B");
        Hostel hostel = new Hostel();
        hostel.setId(5L);
        hostel.setName("Nhà trọ An");
        hostel.setOwner(owner);
        Room room = new Room();
        room.setId(9L);
        room.setName("Phòng 101");
        room.setHostel(hostel);
        RentalContract contract = new RentalContract();
        contract.setId(50L);
        contract.setOwner(owner);
        contract.setRenter(renter);
        contract.setRoom(room);
        Invoice invoice = new Invoice();
        invoice.setId(id);
        invoice.setRentalContract(contract);
        invoice.setBillingMonth(11);
        invoice.setBillingYear(2026);
        invoice.setTotalAmount(total);
        invoice.setStatus(status);
        invoice.setDueDate(LocalDateTime.of(2026, 11, 25, 0, 0));
        return invoice;
    }

    @Test
    void reconcileTransaction_matchingReference_recordsPayment() {
        Invoice inv = invoice(123L, InvoiceStatus.UNPAID, new BigDecimal("3325000"));
        when(invoiceRepository.findWithContractById(123L)).thenReturn(Optional.of(inv));
        when(invoiceService.transactionReferenceExists("SEPAY-92704")).thenReturn(false);
        when(invoiceService.paidAmountOf(inv)).thenReturn(BigDecimal.ZERO);

        int recorded = sePayService.reconcileTransactions(List.of(
                new SePayTransaction(92704L, new BigDecimal("3325000"),
                        "INV123 chuyen tien", "FT24012345678",
                        LocalDateTime.of(2026, 11, 20, 11, 8), "Vietcombank", "1017588888")));

        assertEquals(1, recorded);
        ArgumentCaptor<RecordPaymentRequest> captor =
                ArgumentCaptor.forClass(RecordPaymentRequest.class);
        verify(invoiceService).recordPayment(eq(OWNER_ID), eq(123L), captor.capture());
        assertEquals(0, captor.getValue().amount().compareTo(new BigDecimal("3325000")));
        assertEquals("SEPAY-92704", captor.getValue().transactionReference());
    }

    @Test
    void reconcileTransaction_duplicateSePayId_skipped() {
        when(invoiceService.transactionReferenceExists("SEPAY-92704")).thenReturn(true);

        int recorded = sePayService.reconcileTransactions(List.of(
                new SePayTransaction(92704L, new BigDecimal("3325000"),
                        "INV123 chuyen tien", null, null, null, null)));

        assertEquals(0, recorded);
        verify(invoiceRepository, never()).findWithContractById(any());
    }

    @Test
    void reconcileTransaction_noInvoiceReference_skipped() {
        int recorded = sePayService.reconcileTransactions(List.of(
                new SePayTransaction(92705L, new BigDecimal("500000"),
                        "ca phe voi ban", null, null, null, null)));

        assertEquals(0, recorded);
        verify(invoiceService, never()).recordPayment(any(), any(), any());
    }

    @Test
    void reconcileTransaction_invoiceAlreadyPaid_skipped() {
        Invoice inv = invoice(123L, InvoiceStatus.PAID, new BigDecimal("3325000"));
        when(invoiceRepository.findWithContractById(123L)).thenReturn(Optional.of(inv));
        when(invoiceService.transactionReferenceExists("SEPAY-92706")).thenReturn(false);
        when(invoiceService.paidAmountOf(inv)).thenReturn(new BigDecimal("3325000"));

        int recorded = sePayService.reconcileTransactions(List.of(
                new SePayTransaction(92706L, new BigDecimal("3325000"),
                        "INV123", null, null, null, null)));

        assertEquals(0, recorded);
        verify(invoiceService, never()).recordPayment(any(), any(), any());
    }

    @Test
    void reconcileTransaction_partialPayment_recordsPartOnly() {
        Invoice inv = invoice(123L, InvoiceStatus.OVERDUE, new BigDecimal("3325000"));
        when(invoiceRepository.findWithContractById(123L)).thenReturn(Optional.of(inv));
        when(invoiceService.transactionReferenceExists("SEPAY-92707")).thenReturn(false);
        when(invoiceService.paidAmountOf(inv)).thenReturn(new BigDecimal("3000000"));

        int recorded = sePayService.reconcileTransactions(List.of(
                new SePayTransaction(92707L, new BigDecimal("500000"),
                        "INV123 tra no", null, null, null, null)));

        assertEquals(1, recorded);
        ArgumentCaptor<RecordPaymentRequest> captor =
                ArgumentCaptor.forClass(RecordPaymentRequest.class);
        verify(invoiceService).recordPayment(eq(OWNER_ID), eq(123L), captor.capture());
        // Chỉ ghi nhận phần còn nợ 325000, phần thừa 175000 không ghi.
        assertEquals(0, captor.getValue().amount().compareTo(new BigDecimal("325000")));
    }

    @Test
    void reconcileTransaction_underpaid_recordsTransferredPartOnly() {
        Invoice inv = invoice(123L, InvoiceStatus.OVERDUE, new BigDecimal("3325000"));
        when(invoiceRepository.findWithContractById(123L)).thenReturn(Optional.of(inv));
        when(invoiceService.transactionReferenceExists("SEPAY-92709")).thenReturn(false);
        when(invoiceService.paidAmountOf(inv)).thenReturn(BigDecimal.ZERO);

        int recorded = sePayService.reconcileTransactions(List.of(
                new SePayTransaction(92709L, new BigDecimal("100000"),
                        "INV123 tra truoc", null, null, null, null)));

        // Hóa đơn còn nợ 3325000 mà chỉ chuyển 100000 → ghi nhận 100000 (thiếu).
        assertEquals(1, recorded);
        ArgumentCaptor<RecordPaymentRequest> captor =
                ArgumentCaptor.forClass(RecordPaymentRequest.class);
        verify(invoiceService).recordPayment(eq(OWNER_ID), eq(123L), captor.capture());
        assertEquals(0, captor.getValue().amount().compareTo(new BigDecimal("100000")));
    }

    @Test
    void reconcileTransaction_amountOut_skipped() {
        int recorded = sePayService.reconcileTransactions(List.of(
                new SePayTransaction(92708L, BigDecimal.ZERO,
                        "INV123", null, null, null, null)));

        assertEquals(0, recorded);
    }

    @Test
    void reconcileTransaction_statusConflict_handledQuietly() {
        Invoice inv = invoice(123L, InvoiceStatus.CANCELLED, new BigDecimal("3325000"));
        when(invoiceRepository.findWithContractById(123L)).thenReturn(Optional.of(inv));
        when(invoiceService.transactionReferenceExists("SEPAY-92709")).thenReturn(false);
        when(invoiceService.paidAmountOf(inv)).thenReturn(BigDecimal.ZERO);
        when(invoiceService.recordPayment(any(), any(), any()))
                .thenThrow(new AppException(ErrorCode.PAYMENT_STATUS_CONFLICT,
                        "Chỉ hóa đơn chưa thanh toán hoặc quá hạn.",
                        HttpStatus.CONFLICT));

        int recorded = sePayService.reconcileTransactions(List.of(
                new SePayTransaction(92709L, new BigDecimal("3325000"),
                        "INV123", null, null, null, null)));

        // Lỗi một giao dịch không làm ném exception ra ngoài loạt.
        assertEquals(0, recorded);
    }

    @Test
    void pollAndReconcile_disabled_returnsZero() {
        assertTrue(sePayService.pollAndReconcile() == 0);
        verify(invoiceRepository, never()).findWithContractById(any());
    }
}
