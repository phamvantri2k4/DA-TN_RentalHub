package rentalhub_be.services.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import rentalhub_be.common.constant.InvoiceStatus;
import rentalhub_be.common.constant.RentalContractStatus;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.dto.invoices.CreateInvoiceRequest;
import rentalhub_be.dto.invoices.InvoiceContextResponse;
import rentalhub_be.dto.invoices.InvoiceDetailResponse;
import rentalhub_be.dto.invoices.InvoiceResponse;
import rentalhub_be.dto.utility.UtilityBillResponse;
import rentalhub_be.entities.Hostel;
import rentalhub_be.entities.Invoice;
import rentalhub_be.entities.RentalContract;
import rentalhub_be.entities.Room;
import rentalhub_be.entities.User;
import rentalhub_be.mapper.InvoiceMapper;
import rentalhub_be.repository.InvoiceRepository;
import rentalhub_be.repository.PaymentReminderEmailLogRepository;
import rentalhub_be.services.InvoiceEmailService;
import rentalhub_be.services.RentalContractService;
import rentalhub_be.services.RoomService;
import rentalhub_be.services.UserBankAccountService;
import rentalhub_be.services.UtilityBillService;

class InvoiceServiceImplTest {

    private static final Long OWNER_ID = 1L;
    private static final Long RENTER_ID = 2L;
    private static final Long ROOM_ID = 9L;
    private static final Long CONTRACT_ID = 50L;
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    /** Cố định "hôm nay" = 2026-11-20 để hạn 2026-11-25 chưa quá hạn. */
    private static final Clock CLOCK = Clock.fixed(
            LocalDateTime.of(2026, 11, 20, 9, 0).atZone(ZONE).toInstant(), ZONE);

    private InvoiceRepository invoiceRepository;
    private PaymentReminderEmailLogRepository emailLogRepository;
    private RoomService roomService;
    private RentalContractService rentalContractService;
    private UtilityBillService utilityBillService;
    private UserBankAccountService userBankAccountService;
    private InvoiceEmailService invoiceEmailService;
    private InvoiceServiceImpl invoiceService;

    @BeforeEach
    void setUp() {
        invoiceRepository = org.mockito.Mockito.mock(InvoiceRepository.class);
        emailLogRepository = org.mockito.Mockito.mock(PaymentReminderEmailLogRepository.class);
        roomService = org.mockito.Mockito.mock(RoomService.class);
        rentalContractService = org.mockito.Mockito.mock(RentalContractService.class);
        utilityBillService = org.mockito.Mockito.mock(UtilityBillService.class);
        userBankAccountService = org.mockito.Mockito.mock(UserBankAccountService.class);
        invoiceEmailService = org.mockito.Mockito.mock(InvoiceEmailService.class);
        invoiceService = new InvoiceServiceImpl(
                invoiceRepository, emailLogRepository, roomService, rentalContractService,
                utilityBillService, userBankAccountService, invoiceEmailService,
                new InvoiceMapper(), CLOCK);
    }

    private RentalContract contract() {
        User owner = new User();
        owner.setId(OWNER_ID);
        owner.setFullName("Chủ trọ A");
        owner.setEmail("owner@example.com");
        User renter = new User();
        renter.setId(RENTER_ID);
        renter.setFullName("Người thuê B");
        renter.setEmail("renter@example.com");
        Hostel hostel = new Hostel();
        hostel.setId(5L);
        hostel.setName("Nhà trọ An");
        hostel.setOwner(owner);
        Room room = new Room();
        room.setId(ROOM_ID);
        room.setName("Phòng 101");
        room.setHostel(hostel);
        RentalContract contract = new RentalContract();
        contract.setId(CONTRACT_ID);
        contract.setOwner(owner);
        contract.setRenter(renter);
        contract.setRoom(room);
        contract.setMonthlyPrice(new BigDecimal("3000000"));
        contract.setStartDate(LocalDateTime.of(2026, 1, 1, 0, 0));
        contract.setPaymentDueDay(25);
        contract.setStatus(RentalContractStatus.ACTIVE);
        return contract;
    }

    private UtilityBillResponse utilityBill(
            BigDecimal electricity, BigDecimal water, BigDecimal total, boolean noCharge) {
        return new UtilityBillResponse(
                77L, ROOM_ID, "Phòng 101", "Nhà trọ An",
                11, 2026,
                new BigDecimal("100"), new BigDecimal("150"),
                new BigDecimal("3500"), new BigDecimal("50000"),
                2,
                electricity, water, total,
                noCharge, LocalDateTime.now(), null);
    }

    @Test
    void createInvoiceForContract_withUtility_issuesUnpaidInvoice() {
        RentalContract contract = contract();
        when(invoiceRepository.existsByRentalContract_IdAndBillingYearAndBillingMonth(
                CONTRACT_ID, 2026, 11)).thenReturn(false);
        when(utilityBillService.findBill(OWNER_ID, ROOM_ID, 2026, 11))
                .thenReturn(Optional.of(utilityBill(new BigDecimal("175000"),
                        new BigDecimal("150000"), new BigDecimal("325000"), false)));
        when(invoiceRepository.saveAndFlush(any(Invoice.class))).thenAnswer(invocation -> {
            Invoice saved = invocation.getArgument(0);
            saved.setId(200L);
            return saved;
        });

        Invoice invoice = invoiceService.createInvoiceForContract(contract, 2026, 11, "Ghi chú");

        assertEquals(InvoiceStatus.UNPAID, invoice.getStatus());
        assertNotNull(invoice.getIssuedAt());
        assertEquals(0, invoice.getTotalAmount().compareTo(new BigDecimal("3325000")));
        assertEquals(0, invoice.getElectricityAmount().compareTo(new BigDecimal("175000")));
        assertEquals("Ghi chú", invoice.getNote());
        assertEquals(LocalDateTime.of(2026, 11, 25, 0, 0), invoice.getDueDate());
    }

    @Test
    void createInvoiceForContract_withoutUtility_createsPendingUtility() {
        RentalContract contract = contract();
        when(invoiceRepository.existsByRentalContract_IdAndBillingYearAndBillingMonth(
                CONTRACT_ID, 2026, 11)).thenReturn(false);
        when(utilityBillService.findBill(OWNER_ID, ROOM_ID, 2026, 11))
                .thenReturn(Optional.empty());
        when(invoiceRepository.saveAndFlush(any(Invoice.class))).thenAnswer(invocation -> {
            Invoice saved = invocation.getArgument(0);
            saved.setId(201L);
            return saved;
        });

        Invoice invoice = invoiceService.createInvoiceForContract(contract, 2026, 11, null);

        assertEquals(InvoiceStatus.PENDING_UTILITY, invoice.getStatus());
        assertNull(invoice.getIssuedAt());
        assertNull(invoice.getTotalAmount());
        assertNull(invoice.getElectricityAmount());
        assertEquals(0, invoice.getRentAmount().compareTo(new BigDecimal("3000000")));
    }

    @Test
    void createInvoiceForContract_zeroUnconfirmed_conflict() {
        RentalContract contract = contract();
        when(invoiceRepository.existsByRentalContract_IdAndBillingYearAndBillingMonth(
                CONTRACT_ID, 2026, 11)).thenReturn(false);
        when(utilityBillService.findBill(OWNER_ID, ROOM_ID, 2026, 11))
                .thenReturn(Optional.of(utilityBill(BigDecimal.ZERO, BigDecimal.ZERO,
                        BigDecimal.ZERO, false)));

        AppException exception = assertThrows(AppException.class,
                () -> invoiceService.createInvoiceForContract(contract, 2026, 11, null));

        assertEquals(ErrorCode.UTILITY_BILL_NO_CHARGE_CONFIRMATION_REQUIRED,
                exception.getErrorCode());
        verify(invoiceRepository, never()).saveAndFlush(any(Invoice.class));
    }

    @Test
    void createInvoiceForContract_zeroConfirmed_issuesWithRentOnly() {
        RentalContract contract = contract();
        when(invoiceRepository.existsByRentalContract_IdAndBillingYearAndBillingMonth(
                CONTRACT_ID, 2026, 11)).thenReturn(false);
        when(utilityBillService.findBill(OWNER_ID, ROOM_ID, 2026, 11))
                .thenReturn(Optional.of(utilityBill(BigDecimal.ZERO, BigDecimal.ZERO,
                        BigDecimal.ZERO, true)));
        when(invoiceRepository.saveAndFlush(any(Invoice.class))).thenAnswer(invocation -> {
            Invoice saved = invocation.getArgument(0);
            saved.setId(202L);
            return saved;
        });

        Invoice invoice = invoiceService.createInvoiceForContract(contract, 2026, 11, null);

        assertEquals(InvoiceStatus.UNPAID, invoice.getStatus());
        assertEquals(0, invoice.getTotalAmount().compareTo(new BigDecimal("3000000")));
    }

    @Test
    void createInvoiceForContract_duplicatePeriod_conflict() {
        RentalContract contract = contract();
        when(invoiceRepository.existsByRentalContract_IdAndBillingYearAndBillingMonth(
                CONTRACT_ID, 2026, 11)).thenReturn(true);

        AppException exception = assertThrows(AppException.class,
                () -> invoiceService.createInvoiceForContract(contract, 2026, 11, null));

        assertEquals(ErrorCode.INVOICE_PERIOD_EXISTS, exception.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, exception.getHttpStatus());
    }

    @Test
    void createInvoice_roomNotOwned_forbidden() {
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), any()))
                .thenThrow(new AppException(ErrorCode.AUTH_FORBIDDEN,
                        "Bạn không có quyền tạo hóa đơn cho phòng này.", HttpStatus.FORBIDDEN));

        AppException exception = assertThrows(AppException.class,
                () -> invoiceService.createInvoice(OWNER_ID, ROOM_ID,
                        new CreateInvoiceRequest(11, 2026, null)));

        assertEquals(ErrorCode.AUTH_FORBIDDEN, exception.getErrorCode());
    }

    @Test
    void createInvoice_noContractForPeriod_conflict() {
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), any())).thenReturn(
                contract().getRoom());
        when(rentalContractService.findByRoom_IdAndStatusIn(eq(ROOM_ID), any()))
                .thenReturn(List.of());

        AppException exception = assertThrows(AppException.class,
                () -> invoiceService.createInvoice(OWNER_ID, ROOM_ID,
                        new CreateInvoiceRequest(11, 2026, null)));

        assertEquals(ErrorCode.INVOICE_NO_CONTRACT_FOR_PERIOD, exception.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, exception.getHttpStatus());
    }

    @Test
    void createInvoice_multipleContractsForPeriod_conflict() {
        RentalContract first = contract();
        RentalContract second = contract();
        second.setId(51L);
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), any())).thenReturn(
                first.getRoom());
        when(rentalContractService.findByRoom_IdAndStatusIn(eq(ROOM_ID), any()))
                .thenReturn(List.of(first, second));

        AppException exception = assertThrows(AppException.class,
                () -> invoiceService.createInvoice(OWNER_ID, ROOM_ID,
                        new CreateInvoiceRequest(11, 2026, null)));

        assertEquals(ErrorCode.INVOICE_CONTRACT_CONFLICT, exception.getErrorCode());
    }

    @Test
    void getCreateContext_terminatedAndActiveSamePeriod_prefersActive() {
        RentalContract terminated = contract();
        terminated.setId(51L);
        terminated.setStatus(RentalContractStatus.TERMINATED);
        RentalContract active = contract();
        active.setId(52L);
        active.setStatus(RentalContractStatus.ACTIVE);
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), any())).thenReturn(
                active.getRoom());
        when(rentalContractService.findByRoom_IdAndStatusIn(eq(ROOM_ID), any()))
                .thenReturn(List.of(terminated, active));
        when(utilityBillService.findBill(OWNER_ID, ROOM_ID, 2026, 11))
                .thenReturn(Optional.empty());
        when(invoiceRepository.findByRentalContract_IdAndBillingYearAndBillingMonth(
                52L, 2026, 11)).thenReturn(Optional.empty());

        InvoiceContextResponse result = invoiceService.getCreateContext(
                OWNER_ID, ROOM_ID, 11, 2026);

        // Chọn hợp đồng ACTIVE (id 52) thay vì TERMINATED (id 51).
        assertEquals(52L, result.contractId());
        assertEquals(RentalContractStatus.ACTIVE, result.contractStatus());
    }

    @Test
    void createInvoice_validPeriod_createsInvoice() {
        RentalContract contract = contract();
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), any())).thenReturn(
                contract.getRoom());
        when(rentalContractService.findByRoom_IdAndStatusIn(eq(ROOM_ID), any()))
                .thenReturn(List.of(contract));
        when(invoiceRepository.existsByRentalContract_IdAndBillingYearAndBillingMonth(
                CONTRACT_ID, 2026, 11)).thenReturn(false);
        when(utilityBillService.findBill(OWNER_ID, ROOM_ID, 2026, 11))
                .thenReturn(Optional.empty());
        when(invoiceRepository.saveAndFlush(any(Invoice.class))).thenAnswer(invocation -> {
            Invoice saved = invocation.getArgument(0);
            saved.setId(203L);
            return saved;
        });

        InvoiceResponse result = invoiceService.createInvoice(OWNER_ID, ROOM_ID,
                new CreateInvoiceRequest(11, 2026, null));

        assertEquals(203L, result.id());
        assertEquals(InvoiceStatus.PENDING_UTILITY, result.status());
        assertTrue(result.utilityPending());
    }

    @Test
    void getCreateContext_withExistingInvoice_returnsSnapshot() {
        RentalContract contract = contract();
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), any())).thenReturn(
                contract.getRoom());
        when(rentalContractService.findByRoom_IdAndStatusIn(eq(ROOM_ID), any()))
                .thenReturn(List.of(contract));
        when(utilityBillService.findBill(OWNER_ID, ROOM_ID, 2026, 11))
                .thenReturn(Optional.empty());
        Invoice existing = new Invoice();
        existing.setId(300L);
        existing.setBillingMonth(11);
        existing.setBillingYear(2026);
        existing.setRentAmount(new BigDecimal("3000000"));
        existing.setTotalAmount(new BigDecimal("3325000"));
        existing.setDueDate(LocalDateTime.of(2026, 11, 25, 0, 0));
        existing.setStatus(InvoiceStatus.UNPAID);
        when(invoiceRepository.findByRentalContract_IdAndBillingYearAndBillingMonth(
                CONTRACT_ID, 2026, 11)).thenReturn(Optional.of(existing));

        InvoiceContextResponse result = invoiceService.getCreateContext(
                OWNER_ID, ROOM_ID, 11, 2026);

        assertEquals(300L, result.existingInvoiceId());
        assertEquals(0, result.totalAmount().compareTo(new BigDecimal("3325000")));
    }

    @Test
    void getInvoiceDetail_ownerSeesInvoice() {
        RentalContract contract = contract();
        Invoice invoice = new Invoice();
        invoice.setId(400L);
        invoice.setRentalContract(contract);
        invoice.setBillingMonth(11);
        invoice.setBillingYear(2026);
        invoice.setRentAmount(new BigDecimal("3000000"));
        invoice.setTotalAmount(new BigDecimal("3325000"));
        invoice.setDueDate(LocalDateTime.of(2026, 11, 25, 0, 0));
        invoice.setStatus(InvoiceStatus.UNPAID);
        when(invoiceRepository.findWithContractById(400L)).thenReturn(Optional.of(invoice));
        when(userBankAccountService.readDefaultBankAccount(OWNER_ID))
                .thenReturn(Optional.empty());
        when(emailLogRepository
                .findByRentalContract_IdAndBillingYearAndBillingMonthAndEmailType(
                        eq(CONTRACT_ID), eq(2026), eq(11), any()))
                .thenReturn(Optional.empty());

        InvoiceDetailResponse result = invoiceService.getInvoiceDetail(OWNER_ID, 400L);

        assertEquals(400L, result.id());
        assertEquals("INV400", result.paymentReference());
        assertNotNull(result.payment());
    }

    @Test
    void getInvoiceDetail_renterSeesInvoice() {
        RentalContract contract = contract();
        Invoice invoice = new Invoice();
        invoice.setId(401L);
        invoice.setRentalContract(contract);
        invoice.setBillingMonth(11);
        invoice.setBillingYear(2026);
        invoice.setRentAmount(new BigDecimal("3000000"));
        invoice.setDueDate(LocalDateTime.of(2026, 11, 25, 0, 0));
        invoice.setStatus(InvoiceStatus.PENDING_UTILITY);
        when(invoiceRepository.findWithContractById(401L)).thenReturn(Optional.of(invoice));
        when(userBankAccountService.readDefaultBankAccount(OWNER_ID))
                .thenReturn(Optional.empty());
        when(emailLogRepository
                .findByRentalContract_IdAndBillingYearAndBillingMonthAndEmailType(
                        eq(CONTRACT_ID), eq(2026), eq(11), any()))
                .thenReturn(Optional.empty());

        InvoiceDetailResponse result = invoiceService.getInvoiceDetail(RENTER_ID, 401L);

        assertEquals(401L, result.id());
        assertTrue(result.utilityPending());
    }

    @Test
    void getInvoiceDetail_unrelatedUser_forbidden() {
        RentalContract contract = contract();
        Invoice invoice = new Invoice();
        invoice.setId(402L);
        invoice.setRentalContract(contract);
        invoice.setBillingMonth(11);
        invoice.setBillingYear(2026);
        invoice.setDueDate(LocalDateTime.of(2026, 11, 25, 0, 0));
        invoice.setStatus(InvoiceStatus.UNPAID);
        when(invoiceRepository.findWithContractById(402L)).thenReturn(Optional.of(invoice));

        AppException exception = assertThrows(AppException.class,
                () -> invoiceService.getInvoiceDetail(999L, 402L));

        assertEquals(ErrorCode.INVOICE_ACCESS_DENIED, exception.getErrorCode());
        assertEquals(HttpStatus.FORBIDDEN, exception.getHttpStatus());
    }

    @Test
    void getInvoiceDetail_notFound() {
        when(invoiceRepository.findWithContractById(403L)).thenReturn(Optional.empty());

        AppException exception = assertThrows(AppException.class,
                () -> invoiceService.getInvoiceDetail(OWNER_ID, 403L));

        assertEquals(ErrorCode.INVOICE_NOT_FOUND, exception.getErrorCode());
        assertEquals(HttpStatus.NOT_FOUND, exception.getHttpStatus());
    }
}
