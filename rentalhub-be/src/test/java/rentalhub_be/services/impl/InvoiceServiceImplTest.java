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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import rentalhub_be.common.constant.InvoiceStatus;
import rentalhub_be.common.constant.PaymentMethod;
import rentalhub_be.common.constant.PaymentStatus;
import rentalhub_be.common.constant.RentalContractStatus;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.dto.invoices.CreateInvoiceRequest;
import rentalhub_be.dto.invoices.InvoiceContextResponse;
import rentalhub_be.dto.invoices.InvoiceDebtSummaryResponse;
import rentalhub_be.dto.invoices.InvoiceDetailResponse;
import rentalhub_be.dto.invoices.InvoicePaymentHistoryResponse;
import rentalhub_be.dto.invoices.InvoiceResponse;
import rentalhub_be.dto.invoices.RecordPaymentRequest;
import rentalhub_be.dto.utility.UtilityBillResponse;
import rentalhub_be.entities.Hostel;
import rentalhub_be.entities.Invoice;
import rentalhub_be.entities.RentalContract;
import rentalhub_be.entities.Room;
import rentalhub_be.entities.User;
import rentalhub_be.entities.UtilityBillPayment;
import rentalhub_be.mapper.InvoiceMapper;
import rentalhub_be.repository.InvoiceRepository;
import rentalhub_be.repository.PaymentReminderEmailLogRepository;
import rentalhub_be.repository.UtilityBillPaymentRepository;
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
    private UtilityBillPaymentRepository paymentRepository;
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
        paymentRepository = org.mockito.Mockito.mock(UtilityBillPaymentRepository.class);
        roomService = org.mockito.Mockito.mock(RoomService.class);
        rentalContractService = org.mockito.Mockito.mock(RentalContractService.class);
        utilityBillService = org.mockito.Mockito.mock(UtilityBillService.class);
        userBankAccountService = org.mockito.Mockito.mock(UserBankAccountService.class);
        invoiceEmailService = org.mockito.Mockito.mock(InvoiceEmailService.class);
        // Mặc định chưa có thanh toán nào; test thanh toán sẽ stub lại.
        when(paymentRepository.sumSuccessAmountByInvoiceId(any()))
                .thenReturn(BigDecimal.ZERO);
        when(paymentRepository.sumSuccessAmountByInvoiceIds(any()))
                .thenReturn(List.of());
        invoiceService = new InvoiceServiceImpl(
                invoiceRepository, emailLogRepository, paymentRepository, roomService,
                rentalContractService, utilityBillService, userBankAccountService,
                invoiceEmailService, new InvoiceMapper(), CLOCK);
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
    void getCreateContext_draftContract_returnsContext() {
        // Phòng đã thuê nhưng hợp đồng còn ở DRAFT (ký giấy bên ngoài): vẫn lập được hóa đơn.
        RentalContract draft = contract();
        draft.setStatus(RentalContractStatus.DRAFT);
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), any())).thenReturn(
                draft.getRoom());
        when(rentalContractService.findByRoom_IdAndStatusIn(eq(ROOM_ID), any()))
                .thenReturn(List.of(draft));
        when(utilityBillService.findBill(OWNER_ID, ROOM_ID, 2026, 11))
                .thenReturn(Optional.empty());
        when(invoiceRepository.findByRentalContract_IdAndBillingYearAndBillingMonth(
                CONTRACT_ID, 2026, 11)).thenReturn(Optional.empty());

        InvoiceContextResponse result = invoiceService.getCreateContext(
                OWNER_ID, ROOM_ID, 11, 2026);

        assertEquals(CONTRACT_ID, result.contractId());
        assertEquals(RentalContractStatus.DRAFT, result.contractStatus());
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

    @Test
    void getInvoices_ownerRole_returnsOwnerInvoices() {
        Invoice invoice = sampleInvoice(500L, contract(), InvoiceStatus.UNPAID);
        when(invoiceRepository.findByRentalContract_Owner_Id(eq(OWNER_ID), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(invoice)));

        PageResponse<InvoiceResponse> result = invoiceService.getInvoices(
                OWNER_ID, "OWNER", null, null, PageRequest.of(0, 12));

        assertEquals(1, result.content().size());
        assertEquals(500L, result.content().get(0).id());
        assertEquals(1, result.totalElements());
    }

    @Test
    void getInvoices_renterRoleWithStatus_normalizesStatus() {
        Invoice invoice = sampleInvoice(501L, contract(), InvoiceStatus.PAID);
        when(invoiceRepository.findByRentalContract_Renter_IdAndStatus(
                eq(RENTER_ID), eq(InvoiceStatus.PAID), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(invoice)));

        PageResponse<InvoiceResponse> result = invoiceService.getInvoices(
                RENTER_ID, "RENTER", "paid", null, PageRequest.of(0, 12));

        assertEquals(501L, result.content().get(0).id());
    }

    @Test
    void getInvoices_invalidStatus_badRequest() {
        AppException exception = assertThrows(AppException.class,
                () -> invoiceService.getInvoices(
                        OWNER_ID, "OWNER", "NOPE", null, PageRequest.of(0, 12)));

        assertEquals(ErrorCode.VALIDATION_FAILED, exception.getErrorCode());
        assertEquals(HttpStatus.BAD_REQUEST, exception.getHttpStatus());
    }

    @Test
    void getInvoices_ownerRoleWithRoomId_filtersByRoom() {
        Invoice invoice = sampleInvoice(502L, contract(), InvoiceStatus.UNPAID);
        when(invoiceRepository.findByRentalContract_Room_Id(eq(ROOM_ID), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(invoice)));

        PageResponse<InvoiceResponse> result = invoiceService.getInvoices(
                OWNER_ID, "OWNER", null, ROOM_ID, PageRequest.of(0, 12));

        assertEquals(502L, result.content().get(0).id());
        verify(invoiceRepository).findByRentalContract_Room_Id(eq(ROOM_ID), any(Pageable.class));
    }

    @Test
    void getInvoices_renterRoleWithRoomId_filtersByRenterAndRoom() {
        Invoice invoice = sampleInvoice(503L, contract(), InvoiceStatus.PAID);
        when(invoiceRepository.findByRentalContract_Renter_IdAndRentalContract_Room_Id(
                eq(RENTER_ID), eq(ROOM_ID), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(invoice)));

        PageResponse<InvoiceResponse> result = invoiceService.getInvoices(
                RENTER_ID, "RENTER", null, ROOM_ID, PageRequest.of(0, 12));

        assertEquals(503L, result.content().get(0).id());
        verify(invoiceRepository).findByRentalContract_Renter_IdAndRentalContract_Room_Id(
                eq(RENTER_ID), eq(ROOM_ID), any(Pageable.class));
    }

    @Test
    void markInvoicePaid_unpaidOwner_setsPaid() {
        Invoice invoice = sampleInvoice(600L, contract(), InvoiceStatus.UNPAID);
        when(invoiceRepository.findWithContractById(600L)).thenReturn(Optional.of(invoice));
        when(invoiceRepository.save(any(Invoice.class))).thenAnswer(inv -> inv.getArgument(0));
        stubDetailDependencies();

        InvoiceDetailResponse result = invoiceService.markInvoicePaid(OWNER_ID, 600L);

        assertEquals(InvoiceStatus.PAID, result.status());
        assertNotNull(result.paidAt());
    }

    @Test
    void markInvoicePaid_pendingUtility_conflict() {
        Invoice invoice = sampleInvoice(601L, contract(), InvoiceStatus.PENDING_UTILITY);
        when(invoiceRepository.findWithContractById(601L)).thenReturn(Optional.of(invoice));

        AppException exception = assertThrows(AppException.class,
                () -> invoiceService.markInvoicePaid(OWNER_ID, 601L));

        assertEquals(ErrorCode.INVOICE_STATUS_UPDATE_CONFLICT, exception.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, exception.getHttpStatus());
        verify(invoiceRepository, never()).save(any(Invoice.class));
    }

    @Test
    void markInvoicePaid_alreadyPaid_idempotent() {
        Invoice invoice = sampleInvoice(602L, contract(), InvoiceStatus.PAID);
        when(invoiceRepository.findWithContractById(602L)).thenReturn(Optional.of(invoice));
        stubDetailDependencies();

        InvoiceDetailResponse result = invoiceService.markInvoicePaid(OWNER_ID, 602L);

        assertEquals(InvoiceStatus.PAID, result.status());
        verify(invoiceRepository, never()).save(any(Invoice.class));
    }

    @Test
    void markInvoicePaid_notOwner_forbidden() {
        Invoice invoice = sampleInvoice(603L, contract(), InvoiceStatus.UNPAID);
        when(invoiceRepository.findWithContractById(603L)).thenReturn(Optional.of(invoice));

        AppException exception = assertThrows(AppException.class,
                () -> invoiceService.markInvoicePaid(RENTER_ID, 603L));

        assertEquals(ErrorCode.INVOICE_ACCESS_DENIED, exception.getErrorCode());
        assertEquals(HttpStatus.FORBIDDEN, exception.getHttpStatus());
    }

    @Test
    void cancelInvoice_pendingUtility_setsCancelled() {
        Invoice invoice = sampleInvoice(700L, contract(), InvoiceStatus.PENDING_UTILITY);
        when(invoiceRepository.findWithContractById(700L)).thenReturn(Optional.of(invoice));
        when(invoiceRepository.save(any(Invoice.class))).thenAnswer(inv -> inv.getArgument(0));
        stubDetailDependencies();

        InvoiceDetailResponse result = invoiceService.cancelInvoice(OWNER_ID, 700L);

        assertEquals(InvoiceStatus.CANCELLED, result.status());
    }

    @Test
    void cancelInvoice_paid_conflict() {
        Invoice invoice = sampleInvoice(701L, contract(), InvoiceStatus.PAID);
        when(invoiceRepository.findWithContractById(701L)).thenReturn(Optional.of(invoice));

        AppException exception = assertThrows(AppException.class,
                () -> invoiceService.cancelInvoice(OWNER_ID, 701L));

        assertEquals(ErrorCode.INVOICE_STATUS_UPDATE_CONFLICT, exception.getErrorCode());
        verify(invoiceRepository, never()).save(any(Invoice.class));
    }

    @Test
    void cancelInvoice_notFound() {
        when(invoiceRepository.findWithContractById(702L)).thenReturn(Optional.empty());

        AppException exception = assertThrows(AppException.class,
                () -> invoiceService.cancelInvoice(OWNER_ID, 702L));

        assertEquals(ErrorCode.INVOICE_NOT_FOUND, exception.getErrorCode());
    }

    @Test
    void getOwnerDebtSummary_groupsOverdueInvoicesByRoom() {
        RentalContract contract = contract();
        Invoice older = sampleInvoice(800L, contract, InvoiceStatus.OVERDUE);
        older.setDueDate(LocalDateTime.of(2026, 10, 25, 0, 0));
        older.setTotalAmount(new BigDecimal("5000000"));
        Invoice newer = sampleInvoice(801L, contract, InvoiceStatus.OVERDUE);
        newer.setDueDate(LocalDateTime.of(2026, 11, 15, 0, 0));
        newer.setTotalAmount(new BigDecimal("3325000"));
        when(invoiceRepository.findByRentalContract_Owner_IdAndStatus(
                OWNER_ID, InvoiceStatus.OVERDUE)).thenReturn(List.of(older, newer));

        List<InvoiceDebtSummaryResponse> result = invoiceService.getOwnerDebtSummary(OWNER_ID);

        assertEquals(1, result.size());
        InvoiceDebtSummaryResponse summary = result.get(0);
        assertEquals(CONTRACT_ID, summary.contractId());
        assertEquals(ROOM_ID, summary.roomId());
        assertEquals(2L, summary.overdueCount());
        assertEquals(0, summary.totalDue().compareTo(new BigDecimal("8325000")));
        assertEquals(LocalDate.of(2026, 10, 25), summary.oldestDueDate());
        // Từ 2026-10-25 đến "hôm nay" cố định 2026-11-20 là 26 ngày.
        assertEquals(26, summary.daysOverdue());
    }

    @Test
    void getOwnerDebtSummary_noOverdue_returnsEmpty() {
        when(invoiceRepository.findByRentalContract_Owner_IdAndStatus(
                OWNER_ID, InvoiceStatus.OVERDUE)).thenReturn(List.of());

        assertTrue(invoiceService.getOwnerDebtSummary(OWNER_ID).isEmpty());
    }

    @Test
    void recordPayment_fullAmount_marksInvoicePaid() {
        Invoice invoice = sampleInvoice(900L, contract(), InvoiceStatus.UNPAID);
        when(invoiceRepository.findWithContractById(900L)).thenReturn(Optional.of(invoice));
        when(invoiceRepository.findByIdForUpdate(900L)).thenReturn(Optional.of(invoice));
        List<UtilityBillPayment> savedPayments = new ArrayList<>();
        when(paymentRepository.saveAndFlush(any())).thenAnswer(inv -> {
            UtilityBillPayment saved = inv.getArgument(0);
            saved.setId(7L);
            savedPayments.add(saved);
            return saved;
        });
        when(paymentRepository.findByInvoice_IdOrderByPaidAtDescIdDesc(900L))
                .thenAnswer(inv -> new ArrayList<>(savedPayments));
        stubDetailDependencies();

        InvoicePaymentHistoryResponse result = invoiceService.recordPayment(
                OWNER_ID, 900L, new RecordPaymentRequest(
                        new BigDecimal("3325000"), "CASH", LocalDate.of(2026, 11, 20),
                        "Thu tiền tại chỗ", "FT123"));

        assertEquals(0, result.paidAmount().compareTo(new BigDecimal("3325000")));
        assertEquals(0, result.remainingAmount().compareTo(BigDecimal.ZERO));
        assertEquals(InvoiceStatus.PAID, invoice.getStatus());
        assertNotNull(invoice.getPaidAt());
        assertEquals(1, result.payments().size());
        assertEquals("CASH", result.payments().get(0).paymentMethod());
        assertEquals(PaymentStatus.SUCCESS, result.payments().get(0).status());
        assertEquals("FT123", result.payments().get(0).transactionReference());
    }

    @Test
    void recordPayment_partialAmount_keepsInvoiceUnpaid() {
        Invoice invoice = sampleInvoice(901L, contract(), InvoiceStatus.UNPAID);
        when(invoiceRepository.findWithContractById(901L)).thenReturn(Optional.of(invoice));
        when(invoiceRepository.findByIdForUpdate(901L)).thenReturn(Optional.of(invoice));
        List<UtilityBillPayment> savedPayments = new ArrayList<>();
        when(paymentRepository.saveAndFlush(any())).thenAnswer(inv -> {
            UtilityBillPayment saved = inv.getArgument(0);
            saved.setId(8L);
            savedPayments.add(saved);
            return saved;
        });
        when(paymentRepository.findByInvoice_IdOrderByPaidAtDescIdDesc(901L))
                .thenAnswer(inv -> new ArrayList<>(savedPayments));
        stubDetailDependencies();

        InvoicePaymentHistoryResponse result = invoiceService.recordPayment(
                OWNER_ID, 901L, new RecordPaymentRequest(
                        new BigDecimal("1000000"), "BANK_TRANSFER", null, null, null));

        assertEquals(0, result.paidAmount().compareTo(new BigDecimal("1000000")));
        assertEquals(0, result.remainingAmount().compareTo(new BigDecimal("2325000")));
        assertEquals(InvoiceStatus.UNPAID, invoice.getStatus());
        assertNull(invoice.getPaidAt());
    }

    @Test
    void recordPayment_exceedsRemaining_conflict() {
        Invoice invoice = sampleInvoice(902L, contract(), InvoiceStatus.OVERDUE);
        when(invoiceRepository.findWithContractById(902L)).thenReturn(Optional.of(invoice));
        when(invoiceRepository.findByIdForUpdate(902L)).thenReturn(Optional.of(invoice));
        when(paymentRepository.sumSuccessAmountByInvoiceId(902L))
                .thenReturn(new BigDecimal("3000000"));

        AppException exception = assertThrows(AppException.class,
                () -> invoiceService.recordPayment(OWNER_ID, 902L, new RecordPaymentRequest(
                        new BigDecimal("500000"), "CASH", null, null, null)));

        assertEquals(ErrorCode.PAYMENT_INVALID_AMOUNT, exception.getErrorCode());
        assertEquals(HttpStatus.BAD_REQUEST, exception.getHttpStatus());
        verify(paymentRepository, never()).saveAndFlush(any());
    }

    @Test
    void recordPayment_invalidMethod_conflict() {
        Invoice invoice = sampleInvoice(903L, contract(), InvoiceStatus.UNPAID);
        when(invoiceRepository.findWithContractById(903L)).thenReturn(Optional.of(invoice));

        AppException exception = assertThrows(AppException.class,
                () -> invoiceService.recordPayment(OWNER_ID, 903L, new RecordPaymentRequest(
                        new BigDecimal("100000"), "BITCOIN", null, null, null)));

        assertEquals(ErrorCode.PAYMENT_INVALID_METHOD, exception.getErrorCode());
        verify(paymentRepository, never()).saveAndFlush(any());
    }

    @Test
    void recordPayment_duplicateReference_conflict() {
        Invoice invoice = sampleInvoice(904L, contract(), InvoiceStatus.UNPAID);
        when(invoiceRepository.findWithContractById(904L)).thenReturn(Optional.of(invoice));
        when(invoiceRepository.findByIdForUpdate(904L)).thenReturn(Optional.of(invoice));
        when(paymentRepository.existsByTransactionReference("FT999")).thenReturn(true);

        AppException exception = assertThrows(AppException.class,
                () -> invoiceService.recordPayment(OWNER_ID, 904L, new RecordPaymentRequest(
                        new BigDecimal("100000"), "CASH", null, null, "FT999")));

        assertEquals(ErrorCode.PAYMENT_DUPLICATE, exception.getErrorCode());
        verify(paymentRepository, never()).saveAndFlush(any());
    }

    @Test
    void recordPayment_cancelledInvoice_conflict() {
        Invoice invoice = sampleInvoice(905L, contract(), InvoiceStatus.CANCELLED);
        when(invoiceRepository.findWithContractById(905L)).thenReturn(Optional.of(invoice));
        when(invoiceRepository.findByIdForUpdate(905L)).thenReturn(Optional.of(invoice));

        AppException exception = assertThrows(AppException.class,
                () -> invoiceService.recordPayment(OWNER_ID, 905L, new RecordPaymentRequest(
                        new BigDecimal("100000"), "CASH", null, null, null)));

        assertEquals(ErrorCode.PAYMENT_STATUS_CONFLICT, exception.getErrorCode());
        verify(paymentRepository, never()).saveAndFlush(any());
    }

    @Test
    void recordPayment_notOwner_forbidden() {
        Invoice invoice = sampleInvoice(906L, contract(), InvoiceStatus.UNPAID);
        when(invoiceRepository.findWithContractById(906L)).thenReturn(Optional.of(invoice));

        AppException exception = assertThrows(AppException.class,
                () -> invoiceService.recordPayment(RENTER_ID, 906L, new RecordPaymentRequest(
                        new BigDecimal("100000"), "CASH", null, null, null)));

        assertEquals(ErrorCode.INVOICE_ACCESS_DENIED, exception.getErrorCode());
        verify(paymentRepository, never()).saveAndFlush(any());
    }

    @Test
    void getPaymentHistory_ownerSeesAggregatedHistory() {
        Invoice invoice = sampleInvoice(907L, contract(), InvoiceStatus.UNPAID);
        UtilityBillPayment earlier = new UtilityBillPayment();
        earlier.setId(11L);
        earlier.setInvoice(invoice);
        earlier.setPaidBy(invoice.getRentalContract().getRenter());
        earlier.setAmount(new BigDecimal("500000"));
        earlier.setPaymentMethod(PaymentMethod.CASH);
        earlier.setStatus(PaymentStatus.SUCCESS);
        earlier.setPaidAt(LocalDateTime.of(2026, 11, 10, 8, 0));
        when(invoiceRepository.findWithContractById(907L)).thenReturn(Optional.of(invoice));
        when(paymentRepository.findByInvoice_IdOrderByPaidAtDescIdDesc(907L))
                .thenReturn(List.of(earlier));

        InvoicePaymentHistoryResponse result = invoiceService.getPaymentHistory(
                OWNER_ID, 907L);

        assertEquals(0, result.paidAmount().compareTo(new BigDecimal("500000")));
        assertEquals(0, result.remainingAmount().compareTo(new BigDecimal("2825000")));
        assertEquals(1, result.payments().size());
        assertEquals("Người thuê B", result.payments().get(0).paidByName());
    }

    @Test
    void getPaymentHistory_notRelatedUser_forbidden() {
        Invoice invoice = sampleInvoice(908L, contract(), InvoiceStatus.UNPAID);
        when(invoiceRepository.findWithContractById(908L)).thenReturn(Optional.of(invoice));

        AppException exception = assertThrows(AppException.class,
                () -> invoiceService.getPaymentHistory(999L, 908L));

        assertEquals(ErrorCode.INVOICE_ACCESS_DENIED, exception.getErrorCode());
    }

    private Invoice sampleInvoice(Long id, RentalContract contract, String status) {
        Invoice invoice = new Invoice();
        invoice.setId(id);
        invoice.setRentalContract(contract);
        invoice.setBillingMonth(11);
        invoice.setBillingYear(2026);
        invoice.setRentAmount(new BigDecimal("3000000"));
        invoice.setTotalAmount(new BigDecimal("3325000"));
        invoice.setDueDate(LocalDateTime.of(2026, 11, 25, 0, 0));
        invoice.setStatus(status);
        return invoice;
    }

    private void stubDetailDependencies() {
        when(userBankAccountService.readDefaultBankAccount(OWNER_ID))
                .thenReturn(Optional.empty());
        when(emailLogRepository
                .findByRentalContract_IdAndBillingYearAndBillingMonthAndEmailType(
                        eq(CONTRACT_ID), eq(2026), eq(11), any()))
                .thenReturn(Optional.empty());
    }
}
 