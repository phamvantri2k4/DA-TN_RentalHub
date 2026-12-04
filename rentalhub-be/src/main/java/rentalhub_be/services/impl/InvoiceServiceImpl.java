package rentalhub_be.services.impl;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import rentalhub_be.common.constant.InvoiceEmailType;
import rentalhub_be.common.constant.InvoiceStatus;
import rentalhub_be.common.constant.PaymentMethod;
import rentalhub_be.common.constant.PaymentStatus;
import rentalhub_be.common.constant.RentalContractStatus;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.common.util.InvoiceDueDateCalculator;
import rentalhub_be.common.util.InvoiceReference;
import rentalhub_be.common.util.PageRequestUtils;
import rentalhub_be.dto.invoices.CreateInvoiceRequest;
import rentalhub_be.dto.invoices.InvoiceContextResponse;
import rentalhub_be.dto.invoices.InvoiceDebtSummaryResponse;
import rentalhub_be.dto.invoices.InvoiceDetailResponse;
import rentalhub_be.dto.invoices.InvoiceEmailInfo;
import rentalhub_be.dto.invoices.InvoicePaymentHistoryResponse;
import rentalhub_be.dto.invoices.InvoicePaymentInfo;
import rentalhub_be.dto.invoices.InvoicePaymentRecordResponse;
import rentalhub_be.dto.invoices.InvoicePeriodOverviewResponse;
import rentalhub_be.dto.invoices.InvoicePeriodRoomResponse;
import rentalhub_be.dto.invoices.InvoiceResponse;
import rentalhub_be.dto.invoices.RecordPaymentRequest;
import rentalhub_be.dto.invoices.RoomInvoicePaymentHistoryResponse;
import rentalhub_be.dto.invoices.RoomPaymentHistoryResponse;
import rentalhub_be.dto.utility.UtilityBillResponse;
import rentalhub_be.entities.Invoice;
import rentalhub_be.entities.RentalContract;
import rentalhub_be.entities.Room;
import rentalhub_be.entities.User;
import rentalhub_be.entities.UserBankAccount;
import rentalhub_be.entities.UtilityBillPayment;
import rentalhub_be.mapper.InvoiceMapper;
import rentalhub_be.repository.InvoiceRepository;
import rentalhub_be.repository.PaymentReminderEmailLogRepository;
import rentalhub_be.repository.UtilityBillPaymentRepository;
import rentalhub_be.services.InvoiceEmailService;
import rentalhub_be.services.InvoiceService;
import rentalhub_be.services.RentalContractService;
import rentalhub_be.services.RoomService;
import rentalhub_be.services.UserBankAccountService;
import rentalhub_be.services.UtilityBillService;

@Service
public class InvoiceServiceImpl implements InvoiceService {

    private static final Logger logger = LoggerFactory.getLogger(InvoiceServiceImpl.class);
    private static final String FORBIDDEN_MESSAGE =
            "Bạn không có quyền tạo hóa đơn cho phòng này.";
    /**
     * Trạng thái hợp đồng được dùng để lập hóa đơn. Gồm cả DRAFT/PENDING_SIGNATURE
     * vì hợp đồng thực tế ký giấy bên ngoài, hệ thống chỉ lưu trữ và không có
     * bước kích hoạt thủ công — nhiều phòng đã thuê vẫn giữ hợp đồng ở DRAFT.
     */
    private static final List<String> INVOICE_ELIGIBLE_CONTRACT_STATUSES = List.of(
            RentalContractStatus.ACTIVE,
            RentalContractStatus.PENDING_SIGNATURE,
            RentalContractStatus.DRAFT,
            RentalContractStatus.COMPLETED,
            RentalContractStatus.TERMINATED);
    private static final int DEFAULT_PAGE_SIZE = 12;
    /** Danh sách hóa đơn: kỳ mới nhất trước, cùng kỳ thì bản ghi mới nhất trước. */
    private static final Sort INVOICE_LIST_SORT = Sort.by(
            Sort.Order.desc("billingYear"),
            Sort.Order.desc("billingMonth"),
            Sort.Order.desc("id"));

    private final InvoiceRepository invoiceRepository;
    private final PaymentReminderEmailLogRepository emailLogRepository;
    private final UtilityBillPaymentRepository paymentRepository;
    private final RoomService roomService;
    private final RentalContractService rentalContractService;
    private final UtilityBillService utilityBillService;
    private final UserBankAccountService userBankAccountService;
    private final InvoiceEmailService invoiceEmailService;
    private final InvoiceMapper invoiceMapper;
    private final Clock clock;

    public InvoiceServiceImpl(
            InvoiceRepository invoiceRepository,
            PaymentReminderEmailLogRepository emailLogRepository,
            UtilityBillPaymentRepository paymentRepository,
            RoomService roomService,
            RentalContractService rentalContractService,
            UtilityBillService utilityBillService,
            UserBankAccountService userBankAccountService,
            InvoiceEmailService invoiceEmailService,
            InvoiceMapper invoiceMapper,
            Clock clock) {
        this.invoiceRepository = invoiceRepository;
        this.emailLogRepository = emailLogRepository;
        this.paymentRepository = paymentRepository;
        this.roomService = roomService;
        this.rentalContractService = rentalContractService;
        this.utilityBillService = utilityBillService;
        this.userBankAccountService = userBankAccountService;
        this.invoiceEmailService = invoiceEmailService;
        this.invoiceMapper = invoiceMapper;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public InvoiceContextResponse getCreateContext(
            Long ownerId, Long roomId, Integer periodMonth, Integer periodYear) {
        roomService.getOwnedRoom(ownerId, roomId, FORBIDDEN_MESSAGE);
        validatePeriodBasic(periodMonth, periodYear);

        RentalContract contract = resolveContractForPeriod(roomId, periodYear, periodMonth);
        LocalDate today = LocalDate.now(clock);
        if (today.isBefore(contract.getStartDate().toLocalDate())) {
            throw periodOutOfRange();
        }

        UtilityBillResponse utilityBill = utilityBillService
                .findBill(ownerId, roomId, periodYear, periodMonth)
                .orElse(null);
        Invoice existingInvoice = invoiceRepository
                .findByRentalContract_IdAndBillingYearAndBillingMonth(
                        contract.getId(), periodYear, periodMonth)
                .orElse(null);

        return invoiceMapper.toContext(contract, utilityBill, existingInvoice,
                periodMonth, periodYear, today);
    }

    @Override
    @Transactional
    public InvoiceResponse createInvoice(
            Long ownerId, Long roomId, CreateInvoiceRequest request) {
        roomService.getOwnedRoom(ownerId, roomId, FORBIDDEN_MESSAGE);
        validatePeriodBasic(request.periodMonth(), request.periodYear());

        RentalContract contract = resolveContractForPeriod(
                roomId, request.periodYear(), request.periodMonth());
        LocalDate today = LocalDate.now(clock);
        if (today.isBefore(contract.getStartDate().toLocalDate())) {
            throw periodOutOfRange();
        }

        Invoice invoice = createInvoiceForContract(
                contract, request.periodYear(), request.periodMonth(), request.note());
        return invoiceMapper.toResponse(invoice);
    }

    @Override
    @Transactional
    public Invoice createInvoiceForContract(
            RentalContract contract, int periodYear, int periodMonth, String note) {
        if (invoiceRepository.existsByRentalContract_IdAndBillingYearAndBillingMonth(
                contract.getId(), periodYear, periodMonth)) {
            throw duplicatePeriod();
        }

        Long roomId = contract.getRoom().getId();
        UtilityBillResponse utilityBill = utilityBillService
                .findBill(contract.getOwner().getId(), roomId, periodYear, periodMonth)
                .orElse(null);

        LocalDate today = LocalDate.now(clock);
        LocalDate dueDate = InvoiceDueDateCalculator.calculate(
                contract.getPaymentDueDay(), contract.getStartDate(),
                periodYear, periodMonth)
                .dueDate();

        Invoice invoice = new Invoice();
        invoice.setRentalContract(contract);
        invoice.setBillingMonth(periodMonth);
        invoice.setBillingYear(periodYear);
        invoice.setDueDate(dueDate.atStartOfDay());
        invoice.setNote(normalizeNote(note));
        invoice.setRentAmount(contract.getMonthlyPrice());

        if (isValidUtility(utilityBill)) {
            BigDecimal total = contract.getMonthlyPrice()
                    .add(utilityBill.electricityAmount())
                    .add(utilityBill.waterAmount());
            invoice.setIssuedAt(LocalDateTime.now(clock));
            invoice.setElectricityAmount(utilityBill.electricityAmount());
            invoice.setWaterAmount(utilityBill.waterAmount());
            invoice.setTotalAmount(total);
            invoice.setStatus(today.isAfter(dueDate)
                    ? InvoiceStatus.OVERDUE : InvoiceStatus.UNPAID);
        } else if (utilityBill != null) {
            // Bản ghi tổng 0 chưa xác nhận: không đủ điều kiện phát hành.
            throw noChargeConfirmationRequired();
        } else {
            invoice.setStatus(InvoiceStatus.PENDING_UTILITY);
        }

        try {
            Invoice saved = invoiceRepository.saveAndFlush(invoice);
            if (isIssued(saved)) {
                dispatchInvoiceEmailAfterCommit(saved);
            }
            return saved;
        } catch (DataIntegrityViolationException exception) {
            // Hai request đồng thời: unique key chặn bản ghi thứ hai.
            throw duplicatePeriod();
        }
    }

    @Override
    @Transactional(readOnly = true)
    public InvoiceDetailResponse getInvoiceDetail(Long userId, Long invoiceId) {
        Invoice invoice = invoiceRepository.findWithContractById(invoiceId)
                .orElseThrow(() -> new AppException(ErrorCode.INVOICE_NOT_FOUND,
                        "Không tìm thấy hóa đơn.", HttpStatus.NOT_FOUND));

        RentalContract contract = invoice.getRentalContract();
        boolean isRenter = contract.getRenter().getId().equals(userId);
        boolean isOwner = contract.getOwner().getId().equals(userId);
        if (!isRenter && !isOwner) {
            throw new AppException(ErrorCode.INVOICE_ACCESS_DENIED,
                    "Bạn không có quyền xem hóa đơn này.", HttpStatus.FORBIDDEN);
        }

        return mapDetail(invoice);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<InvoiceResponse> getInvoices(
            Long userId, String role, String status, Long roomId, Pageable pageable) {
        Pageable pageRequest = PageRequestUtils.sanitize(
                pageable, DEFAULT_PAGE_SIZE, INVOICE_LIST_SORT);
        String normalizedStatus = normalizeStatusFilter(status);

        Page<Invoice> invoices;
        if ("OWNER".equals(role)) {
            if (roomId != null) {
                invoices = normalizedStatus == null
                        ? invoiceRepository.findByRentalContract_Room_Id(roomId, pageRequest)
                        : invoiceRepository.findByRentalContract_Room_IdAndStatus(
                                roomId, normalizedStatus, pageRequest);
            } else {
                invoices = normalizedStatus == null
                        ? invoiceRepository.findByRentalContract_Owner_Id(userId, pageRequest)
                        : invoiceRepository.findByRentalContract_Owner_IdAndStatus(
                                userId, normalizedStatus, pageRequest);
            }
        } else if ("RENTER".equals(role)) {
            if (roomId != null) {
                invoices = normalizedStatus == null
                        ? invoiceRepository.findByRentalContract_Renter_IdAndRentalContract_Room_Id(
                                userId, roomId, pageRequest)
                        : invoiceRepository.findByRentalContract_Renter_IdAndRentalContract_Room_IdAndStatus(
                                userId, roomId, normalizedStatus, pageRequest);
            } else {
                invoices = normalizedStatus == null
                        ? invoiceRepository.findByRentalContract_Renter_Id(userId, pageRequest)
                        : invoiceRepository.findByRentalContract_Renter_IdAndStatus(
                                userId, normalizedStatus, pageRequest);
            }
        } else {
            throw new AppException(ErrorCode.AUTH_FORBIDDEN,
                    "Bạn không có quyền xem danh sách hóa đơn.", HttpStatus.FORBIDDEN);
        }

        return PageResponse.of(invoices.map(invoiceMapper::toResponse));
    }

    @Override
    @Transactional(readOnly = true)
    public InvoicePeriodOverviewResponse getPeriodOverview(
            Long ownerId, Integer periodMonth, Integer periodYear) {
        validatePeriodBasic(periodMonth, periodYear);

        LocalDate monthStart = LocalDate.of(periodYear, periodMonth, 1);
        LocalDateTime monthEnd = monthStart.plusMonths(1).atStartOfDay();

        // Phòng đang thuê trong kỳ: hợp đồng hiện hành hoặc hợp đồng đã kết
        // thúc nhưng còn phủ tháng này (có thể vẫn còn hóa đơn chưa thu).
        Map<Long, RentalContract> contractByRoom = new LinkedHashMap<>();
        for (RentalContract contract : rentalContractService
                .findByOwner_IdAndStatusIn(ownerId, INVOICE_ELIGIBLE_CONTRACT_STATUSES)) {
            LocalDateTime start = contract.getStartDate();
            LocalDateTime end = contract.getEndDate();
            boolean coversMonth = start != null && start.isBefore(monthEnd)
                    && (end == null || !end.isBefore(monthStart.atStartOfDay()));
            if (!coversMonth) {
                continue;
            }
            RentalContract current = contractByRoom.get(contract.getRoom().getId());
            if (current == null || start.isAfter(current.getStartDate())) {
                contractByRoom.put(contract.getRoom().getId(), contract);
            }
        }

        Map<Long, Invoice> invoiceByContract = new LinkedHashMap<>();
        for (Invoice invoice : invoiceRepository
                .findByRentalContract_Owner_IdAndBillingYearAndBillingMonth(
                        ownerId, periodYear, periodMonth)) {
            invoiceByContract.putIfAbsent(invoice.getRentalContract().getId(), invoice);
        }

        List<Long> unsettledInvoiceIds = invoiceByContract.values().stream()
                .filter(invoice -> InvoiceStatus.UNPAID.equals(invoice.getStatus())
                        || InvoiceStatus.OVERDUE.equals(invoice.getStatus()))
                .map(Invoice::getId)
                .toList();
        Map<Long, BigDecimal> paidByInvoice = new LinkedHashMap<>();
        if (!unsettledInvoiceIds.isEmpty()) {
            for (Object[] row : paymentRepository
                    .sumSuccessAmountByInvoiceIds(unsettledInvoiceIds)) {
                paidByInvoice.put((Long) row[0], (BigDecimal) row[1]);
            }
        }

        LocalDate today = LocalDate.now(clock);
        BigDecimal paidTotal = BigDecimal.ZERO;
        BigDecimal unpaidTotal = BigDecimal.ZERO;
        BigDecimal overdueTotal = BigDecimal.ZERO;
        long paidRooms = 0;
        long unpaidRooms = 0;
        long overdueRooms = 0;
        long pendingRooms = 0;
        long emptyRooms = 0;
        List<InvoicePeriodRoomResponse> rooms = new ArrayList<>();

        for (RentalContract contract : contractByRoom.values()) {
            Room room = contract.getRoom();
            Invoice invoice = invoiceByContract.get(contract.getId());
            String status = invoice == null ? "NOT_CREATED" : invoice.getStatus();
            BigDecimal total = invoice != null && invoice.getTotalAmount() != null
                    ? invoice.getTotalAmount() : null;
            BigDecimal paid = BigDecimal.ZERO;
            if (invoice != null) {
                paid = InvoiceStatus.PAID.equals(status)
                        ? (total != null ? total : BigDecimal.ZERO)
                        : paidByInvoice.getOrDefault(invoice.getId(), BigDecimal.ZERO);
            }
            BigDecimal outstanding = total != null
                    ? total.subtract(paid).max(BigDecimal.ZERO) : BigDecimal.ZERO;
            paidTotal = paidTotal.add(paid);

            switch (status) {
                case InvoiceStatus.PAID -> paidRooms++;
                case InvoiceStatus.UNPAID -> {
                    unpaidRooms++;
                    unpaidTotal = unpaidTotal.add(outstanding);
                }
                case InvoiceStatus.OVERDUE -> {
                    overdueRooms++;
                    overdueTotal = overdueTotal.add(outstanding);
                }
                case InvoiceStatus.PENDING_UTILITY -> pendingRooms++;
                default -> {
                    if (invoice == null) {
                        emptyRooms++;
                    }
                }
            }

            LocalDate dueDate = invoice != null && invoice.getDueDate() != null
                    ? invoice.getDueDate().toLocalDate() : null;
            long overdueDays = 0;
            if (InvoiceStatus.OVERDUE.equals(status) && dueDate != null) {
                overdueDays = Math.max(0, ChronoUnit.DAYS.between(dueDate, today));
            }

            rooms.add(new InvoicePeriodRoomResponse(
                    room.getId(),
                    room.getName(),
                    room.getHostel().getId(),
                    room.getHostel().getName(),
                    contract.getId(),
                    contract.getRenter().getId(),
                    contract.getRenter().getFullName(),
                    invoice != null ? invoice.getId() : null,
                    status,
                    total,
                    paid,
                    dueDate,
                    overdueDays));
        }

        rooms.sort(Comparator
                .comparing(InvoicePeriodRoomResponse::hostelName,
                        String.CASE_INSENSITIVE_ORDER)
                .thenComparing(InvoicePeriodRoomResponse::roomName,
                        String.CASE_INSENSITIVE_ORDER));

        return new InvoicePeriodOverviewResponse(
                periodMonth,
                periodYear,
                paidTotal,
                unpaidTotal,
                overdueTotal,
                paidRooms,
                unpaidRooms,
                overdueRooms,
                pendingRooms,
                emptyRooms,
                rooms);
    }

    @Override
    @Transactional
    public InvoiceDetailResponse markInvoicePaid(Long ownerId, Long invoiceId) {
        Invoice invoice = requireOwnedInvoice(ownerId, invoiceId);
        String status = invoice.getStatus();
        if (InvoiceStatus.PAID.equals(status)) {
            // Đã thanh toán: giữ nguyên, trả về để UI không báo lỗi khi bấm lại.
            return mapDetail(invoice);
        }
        if (!InvoiceStatus.UNPAID.equals(status) && !InvoiceStatus.OVERDUE.equals(status)) {
            throw invoiceStatusConflict(
                    "Chỉ hóa đơn chưa thanh toán hoặc quá hạn mới có thể đánh dấu đã thanh toán.");
        }

        LocalDateTime now = LocalDateTime.now(clock);
        invoice.setStatus(InvoiceStatus.PAID);
        invoice.setPaidAt(now);
        invoice.setUpdatedAt(now);
        return mapDetail(invoiceRepository.save(invoice));
    }

    @Override
    @Transactional
    public InvoicePaymentHistoryResponse recordPayment(
            Long ownerId, Long invoiceId, RecordPaymentRequest request) {
        Invoice invoice = requireOwnedInvoice(ownerId, invoiceId);
        validatePaymentMethod(request.paymentMethod());
        BigDecimal amount = request.amount();
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new AppException(ErrorCode.PAYMENT_INVALID_AMOUNT,
                    "Số tiền thanh toán phải lớn hơn 0.", HttpStatus.BAD_REQUEST);
        }

        // Khóa hàng hóa đơn: hai request đồng thời xếp hàng, bản sau đọc lại
        // số nợ còn lại sau khi bản trước commit — không thể vượt nợ.
        Invoice lockedInvoice = invoiceRepository.findByIdForUpdate(invoiceId)
                .orElse(invoice);
        String status = lockedInvoice.getStatus();
        if (!InvoiceStatus.UNPAID.equals(status) && !InvoiceStatus.OVERDUE.equals(status)) {
            throw new AppException(ErrorCode.PAYMENT_STATUS_CONFLICT,
                    "Chỉ hóa đơn chưa thanh toán hoặc quá hạn mới ghi nhận được thanh toán.",
                    HttpStatus.CONFLICT);
        }

        String reference = normalizeTransactionReference(request.transactionReference());
        if (reference != null && paymentRepository.existsByTransactionReference(reference)) {
            throw new AppException(ErrorCode.PAYMENT_DUPLICATE,
                    "Mã tham chiếu giao dịch đã tồn tại.", HttpStatus.CONFLICT);
        }

        BigDecimal total = lockedInvoice.getTotalAmount() != null
                ? lockedInvoice.getTotalAmount() : BigDecimal.ZERO;
        BigDecimal paidSoFar = paymentRepository
                .sumSuccessAmountByInvoiceId(invoiceId);
        BigDecimal remaining = total.subtract(paidSoFar).max(BigDecimal.ZERO);
        if (amount.compareTo(remaining) > 0) {
            throw new AppException(ErrorCode.PAYMENT_INVALID_AMOUNT,
                    "Số tiền vượt quá số tiền còn nợ của hóa đơn (còn nợ "
                            + remaining.toPlainString() + ").", HttpStatus.BAD_REQUEST);
        }

        LocalDateTime now = LocalDateTime.now(clock);
        LocalDateTime transactionAt = request.transactionDate() != null
                ? request.transactionDate().atStartOfDay() : now;
        UtilityBillPayment payment = new UtilityBillPayment();
        payment.setInvoice(lockedInvoice);
        payment.setPaidBy(lockedInvoice.getRentalContract().getRenter());
        payment.setAmount(amount);
        payment.setPaymentMethod(normalizePaymentMethod(request.paymentMethod()));
        payment.setStatus(PaymentStatus.SUCCESS);
        payment.setTransactionReference(reference);
        payment.setPaidAt(transactionAt);
        payment.setNote(normalizeNote(request.note()));

        try {
            paymentRepository.saveAndFlush(payment);
        } catch (DataIntegrityViolationException exception) {
            // Hai request đồng thời trùng mã tham chiếu: unique key chặn bản ghi sau.
            throw new AppException(ErrorCode.PAYMENT_DUPLICATE,
                    "Mã tham chiếu giao dịch đã tồn tại.", HttpStatus.CONFLICT);
        }

        if (amount.compareTo(remaining) == 0) {
            // Đủ nợ: chốt hóa đơn thành PAID trong cùng transaction.
            lockedInvoice.setStatus(InvoiceStatus.PAID);
            lockedInvoice.setPaidAt(now);
            lockedInvoice.setUpdatedAt(now);
            invoiceRepository.save(lockedInvoice);
        }

        return buildPaymentHistory(lockedInvoice);
    }

    @Override
    @Transactional(readOnly = true)
    public InvoicePaymentHistoryResponse getPaymentHistory(Long userId, Long invoiceId) {
        Invoice invoice = invoiceRepository.findWithContractById(invoiceId)
                .orElseThrow(() -> new AppException(ErrorCode.INVOICE_NOT_FOUND,
                        "Không tìm thấy hóa đơn.", HttpStatus.NOT_FOUND));
        RentalContract contract = invoice.getRentalContract();
        boolean isRenter = contract.getRenter().getId().equals(userId);
        boolean isOwner = contract.getOwner().getId().equals(userId);
        if (!isRenter && !isOwner) {
            throw new AppException(ErrorCode.INVOICE_ACCESS_DENIED,
                    "Bạn không có quyền xem lịch sử thanh toán của hóa đơn này.",
                    HttpStatus.FORBIDDEN);
        }
        return buildPaymentHistory(invoice);
    }

    @Override
    @Transactional(readOnly = true)
    public RoomPaymentHistoryResponse getRoomPaymentHistory(Long userId, Long roomId) {
        // Màn hình này thuộc chủ trọ: chỉ chủ sở hữu phòng được xem.
        Room room = roomService.getOwnedRoom(userId, roomId,
                "Bạn không có quyền xem lịch sử thanh toán của phòng này.");
        List<UtilityBillPayment> payments = paymentRepository.findByRoom(roomId);
        // Nhóm theo hóa đơn, giữ thứ tự lần thanh toán mới nhất trước.
        LinkedHashMap<Long, List<UtilityBillPayment>> byInvoice = new LinkedHashMap<>();
        for (UtilityBillPayment payment : payments) {
            byInvoice.computeIfAbsent(payment.getInvoice().getId(),
                    k -> new ArrayList<>()).add(payment);
        }
        List<RoomInvoicePaymentHistoryResponse> invoices = new ArrayList<>();
        for (Map.Entry<Long, List<UtilityBillPayment>> entry : byInvoice.entrySet()) {
            Invoice invoice = entry.getValue().get(0).getInvoice();
            BigDecimal total = invoice.getTotalAmount() != null
                    ? invoice.getTotalAmount() : BigDecimal.ZERO;
            List<UtilityBillPayment> list = entry.getValue();
            BigDecimal paid = list.stream()
                    .filter(p -> PaymentStatus.SUCCESS.equals(p.getStatus()))
                    .map(UtilityBillPayment::getAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            if (InvoiceStatus.PAID.equals(invoice.getStatus())) {
                // Hóa đơn có thể được đánh dấu PAID thủ công, không có ledger.
                paid = total;
            }
            invoices.add(new RoomInvoicePaymentHistoryResponse(
                    invoice.getId(),
                    invoice.getBillingMonth(),
                    invoice.getBillingYear(),
                    invoice.getStatus(),
                    total,
                    paid,
                    total.subtract(paid).max(BigDecimal.ZERO),
                    list.stream().map(invoiceMapper::toPaymentRecord).toList()));
        }
        return new RoomPaymentHistoryResponse(roomId, room.getName(), invoices);
    }

    @Override
    @Transactional
    public InvoiceDetailResponse cancelInvoice(Long ownerId, Long invoiceId) {
        Invoice invoice = requireOwnedInvoice(ownerId, invoiceId);
        String status = invoice.getStatus();
        if (InvoiceStatus.CANCELLED.equals(status)) {
            // Đã huỷ: giữ nguyên, trả về để UI không báo lỗi khi bấm lại.
            return mapDetail(invoice);
        }
        if (InvoiceStatus.PAID.equals(status)) {
            throw invoiceStatusConflict("Hóa đơn đã thanh toán nên không thể huỷ.");
        }

        LocalDateTime now = LocalDateTime.now(clock);
        invoice.setStatus(InvoiceStatus.CANCELLED);
        invoice.setUpdatedAt(now);
        return mapDetail(invoiceRepository.save(invoice));
    }

    @Override
    @Transactional(readOnly = true)
    public List<InvoiceDebtSummaryResponse> getOwnerDebtSummary(Long ownerId) {
        List<Invoice> overdueInvoices = invoiceRepository
                .findByRentalContract_Owner_IdAndStatus(ownerId, InvoiceStatus.OVERDUE);
        LocalDate today = LocalDate.now(clock);
        // Số đã nhận thành công của từng hóa đơn (thanh toán một phần nhiều lần).
        Map<Long, BigDecimal> paidByInvoice = new LinkedHashMap<>();
        if (!overdueInvoices.isEmpty()) {
            List<Long> invoiceIds = overdueInvoices.stream()
                    .map(Invoice::getId)
                    .toList();
            for (Object[] row : paymentRepository.sumSuccessAmountByInvoiceIds(invoiceIds)) {
                paidByInvoice.put((Long) row[0], (BigDecimal) row[1]);
            }
        }
        Map<Long, List<Invoice>> byContract = overdueInvoices.stream()
                .collect(Collectors.groupingBy(
                        invoice -> invoice.getRentalContract().getId(),
                        LinkedHashMap::new, Collectors.toList()));

        List<InvoiceDebtSummaryResponse> summaries = new ArrayList<>();
        for (List<Invoice> group : byContract.values()) {
            RentalContract contract = group.get(0).getRentalContract();
            Room room = contract.getRoom();
            BigDecimal totalDue = group.stream()
                    .map(invoice -> {
                        BigDecimal total = invoice.getTotalAmount() != null
                                ? invoice.getTotalAmount() : BigDecimal.ZERO;
                        BigDecimal paid = paidByInvoice
                                .getOrDefault(invoice.getId(), BigDecimal.ZERO);
                        return total.subtract(paid).max(BigDecimal.ZERO);
                    })
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            LocalDate oldestDueDate = group.stream()
                    .map(invoice -> invoice.getDueDate().toLocalDate())
                    .min(LocalDate::compareTo)
                    .orElse(today);
            long daysOverdue = Math.max(0, ChronoUnit.DAYS.between(oldestDueDate, today));
            summaries.add(new InvoiceDebtSummaryResponse(
                    contract.getId(),
                    room.getId(),
                    room.getName(),
                    room.getHostel().getId(),
                    room.getHostel().getName(),
                    contract.getRenter().getId(),
                    contract.getRenter().getFullName(),
                    (long) group.size(),
                    totalDue,
                    oldestDueDate,
                    daysOverdue));
        }

        // Nợ lâu nhất trước; cùng số ngày thì nợ nhiều hơn trước.
        summaries.sort(Comparator.comparingLong(InvoiceDebtSummaryResponse::daysOverdue)
                .reversed()
                .thenComparing(InvoiceDebtSummaryResponse::totalDue,
                        Comparator.reverseOrder()));
        return summaries;
    }

    /** Tải hóa đơn và bảo đảm người gọi là chủ trọ của hợp đồng. */
    private Invoice requireOwnedInvoice(Long userId, Long invoiceId) {
        Invoice invoice = invoiceRepository.findWithContractById(invoiceId)
                .orElseThrow(() -> new AppException(ErrorCode.INVOICE_NOT_FOUND,
                        "Không tìm thấy hóa đơn.", HttpStatus.NOT_FOUND));
        if (!invoice.getRentalContract().getOwner().getId().equals(userId)) {
            throw new AppException(ErrorCode.INVOICE_ACCESS_DENIED,
                    "Bạn không có quyền quản lý hóa đơn này.", HttpStatus.FORBIDDEN);
        }
        return invoice;
    }

    private InvoiceDetailResponse mapDetail(Invoice invoice) {
        InvoicePaymentInfo payment = buildPaymentInfo(invoice);
        InvoiceEmailInfo email = buildEmailInfo(invoice);
        return invoiceMapper.toDetail(invoice, payment, email,
                paidAmountOf(invoice), remainingAmountOf(invoice));
    }

    /** Tổng các payment SUCCESS của hóa đơn; mặc định 0 khi chưa có. */
    @Override
    public BigDecimal paidAmountOf(Invoice invoice) {
        if (invoice.getId() == null) {
            return BigDecimal.ZERO;
        }
        return paymentRepository.sumSuccessAmountByInvoiceId(invoice.getId());
    }

    /** Số tiền còn nợ = tổng hóa đơn − đã trả, không âm. */
    private BigDecimal remainingAmountOf(Invoice invoice) {
        BigDecimal total = invoice.getTotalAmount() != null
                ? invoice.getTotalAmount() : BigDecimal.ZERO;
        BigDecimal paid = InvoiceStatus.PAID.equals(invoice.getStatus())
                ? total : paidAmountOf(invoice);
        return total.subtract(paid).max(BigDecimal.ZERO);
    }

    /** Lịch sử thanh toán + tổng đã nhận/còn nợ của hóa đơn. */
    private InvoicePaymentHistoryResponse buildPaymentHistory(Invoice invoice) {
        BigDecimal total = invoice.getTotalAmount() != null
                ? invoice.getTotalAmount() : BigDecimal.ZERO;
        List<UtilityBillPayment> payments =
                paymentRepository.findByInvoice_IdOrderByPaidAtDescIdDesc(invoice.getId());
        BigDecimal paid = payments.stream()
                .filter(payment -> PaymentStatus.SUCCESS.equals(payment.getStatus()))
                .map(UtilityBillPayment::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (InvoiceStatus.PAID.equals(invoice.getStatus())) {
            // Hóa đơn có thể được đánh dấu PAID thủ công, không có ledger.
            paid = total;
        }
        BigDecimal remaining = total.subtract(paid).max(BigDecimal.ZERO);
        List<InvoicePaymentRecordResponse> records = payments.stream()
                .map(invoiceMapper::toPaymentRecord)
                .toList();
        return new InvoicePaymentHistoryResponse(
                invoice.getId(), total, paid, remaining, records);
    }

    /** Kiểm tra phương thức thanh toán theo PaymentMethod.ALL. */
    private void validatePaymentMethod(String paymentMethod) {
        String normalized = normalizePaymentMethod(paymentMethod);
        if (!PaymentMethod.ALL.contains(normalized)) {
            throw new AppException(ErrorCode.PAYMENT_INVALID_METHOD,
                    "Phương thức thanh toán không hợp lệ.", HttpStatus.BAD_REQUEST);
        }
    }

    private String normalizePaymentMethod(String paymentMethod) {
        return paymentMethod == null ? "" : paymentMethod.trim().toUpperCase(Locale.ROOT);
    }

    private String normalizeTransactionReference(String reference) {
        if (reference == null || reference.isBlank()) {
            return null;
        }
        return reference.trim();
    }

    @Override
    public boolean transactionReferenceExists(String transactionReference) {
        return paymentRepository.existsByTransactionReference(transactionReference);
    }

    @Override
    public void dispatchInvoiceEmailAfterCommit(Invoice invoice) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            // Không có transaction (ví dụ gọi ngoài luồng @Transactional): gửi ngay.
            sendInvoiceEmailQuietly(invoice);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                sendInvoiceEmailQuietly(invoice);
            }
        });
    }

    /** Gửi email hóa đơn, nuốt lỗi để không làm mất hóa đơn đã commit. */
    private void sendInvoiceEmailQuietly(Invoice invoice) {
        try {
            String status = invoiceEmailService.sendInvoiceIssuedEmail(
                    invoice, LocalDateTime.now(clock));
            logger.info("[Invoice] Email hóa đơn {} trạng thái {}.",
                    invoice.getId(), status);
        } catch (RuntimeException exception) {
            logger.error("[Invoice] Gửi email hóa đơn {} lỗi.",
                    invoice.getId(), exception);
        }
    }

    /** Thông tin thanh toán chỉ đọc; payable chỉ khi UNPAID/OVERDUE có ngân hàng. */
    private InvoicePaymentInfo buildPaymentInfo(Invoice invoice) {
        String status = invoice.getStatus();
        UserBankAccount bank = userBankAccountService
                .readDefaultBankAccount(invoice.getRentalContract().getOwner().getId())
                .orElse(null);
        boolean hasBank = bank != null;
        boolean payable = (InvoiceStatus.UNPAID.equals(status)
                || InvoiceStatus.OVERDUE.equals(status)) && hasBank;

        String reason = null;
        if (InvoiceStatus.PENDING_UTILITY.equals(status)) {
            reason = "UTILITY_PENDING";
        } else if (InvoiceStatus.CANCELLED.equals(status)) {
            reason = "CANCELLED";
        } else if (InvoiceStatus.PAID.equals(status)) {
            reason = "ALREADY_PAID";
        } else if (!hasBank) {
            reason = "PAYMENT_METHOD_NOT_CONFIGURED";
        }

        String reference = InvoiceReference.paymentReference(invoice.getId());
        if (!hasBank) {
            return new InvoicePaymentInfo(false, false, reason, null, null, null,
                    reference, null);
        }
        return new InvoicePaymentInfo(true, payable, reason,
                bank.getBankName() != null ? bank.getBankName() : bank.getBankId(),
                bank.getBankAccountNo(),
                bank.getBankAccountName(),
                reference,
                "Chuyển khoản đúng số tiền và ghi mã " + reference + " trong nội dung.");
    }

    private InvoiceEmailInfo buildEmailInfo(Invoice invoice) {
        return emailLogRepository.findByRentalContract_IdAndBillingYearAndBillingMonthAndEmailType(
                        invoice.getRentalContract().getId(), invoice.getBillingYear(),
                        invoice.getBillingMonth(), InvoiceEmailType.INVOICE_ISSUED)
                .map(log -> new InvoiceEmailInfo(
                        log.getEmailStatus(), log.getSentAt(), log.getAttemptCount()))
                .orElseGet(() -> invoiceMapper.toEmailInfo(invoice));
    }

    /**
     * Hợp đồng phù hợp với kỳ. Một phòng có thể có nhiều hợp đồng phủ cùng kỳ
     * (người cũ trả phòng, người mới dọn vào trong cùng tháng), nên ưu tiên hợp
     * đồng đang hiệu lực. Chỉ báo xung đột khi có nhiều hơn một hợp đồng ACTIVE
     * cùng phủ kỳ; nếu không còn ACTIVE thì lấy hợp đồng bắt đầu muộn nhất.
     */
    private RentalContract resolveContractForPeriod(Long roomId, int periodYear, int periodMonth) {
        List<RentalContract> covering = rentalContractService
                .findByRoom_IdAndStatusIn(roomId, INVOICE_ELIGIBLE_CONTRACT_STATUSES).stream()
                .filter(contract -> contractCoversPeriod(contract, periodYear, periodMonth))
                .toList();
        if (covering.isEmpty()) {
            throw new AppException(ErrorCode.INVOICE_NO_CONTRACT_FOR_PERIOD,
                    "Phòng chưa có hợp đồng phù hợp với kỳ đã chọn nên không thể tạo hóa đơn.",
                    HttpStatus.CONFLICT);
        }

        List<RentalContract> active = covering.stream()
                .filter(contract -> RentalContractStatus.ACTIVE.equals(contract.getStatus()))
                .toList();
        if (active.size() > 1) {
            throw new AppException(ErrorCode.INVOICE_CONTRACT_CONFLICT,
                    "Phòng có nhiều hơn một hợp đồng đang hiệu lực cho kỳ đã chọn. "
                            + "Vui lòng kiểm tra dữ liệu hợp đồng.",
                    HttpStatus.CONFLICT);
        }
        if (active.size() == 1) {
            return active.get(0);
        }

        // Không còn hợp đồng hiệu lực: dùng hợp đồng của người thuê gần nhất.
        return covering.stream()
                .max(Comparator.comparing(RentalContract::getStartDate)
                        .thenComparing(RentalContract::getId,
                                Comparator.nullsFirst(Comparator.naturalOrder())))
                .orElseThrow();
    }

    /** Kỳ thuộc khoảng tháng [startDate, endDate] của hợp đồng (endDate null = không giới hạn). */
    private boolean contractCoversPeriod(RentalContract contract, int periodYear, int periodMonth) {
        LocalDate start = contract.getStartDate().toLocalDate();
        YearMonth period = YearMonth.of(periodYear, periodMonth);
        if (period.isBefore(YearMonth.from(start))) {
            return false;
        }
        if (contract.getEndDate() != null
                && period.isAfter(YearMonth.from(contract.getEndDate().toLocalDate()))) {
            return false;
        }
        return true;
    }

    /** Đủ điều kiện phát hành: bản ghi tổng > 0, hoặc tổng 0 đã xác nhận. */
    private boolean isValidUtility(UtilityBillResponse utilityBill) {
        if (utilityBill == null) {
            return false;
        }
        BigDecimal total = utilityBill.totalAmount();
        if (total == null) {
            return false;
        }
        if (total.compareTo(BigDecimal.ZERO) > 0) {
            return true;
        }
        return utilityBill.noChargeConfirmed();
    }

    private String normalizeNote(String note) {
        if (note == null || note.isBlank()) {
            return null;
        }
        return note.trim();
    }

    private boolean isIssued(Invoice invoice) {
        return invoice.getIssuedAt() != null;
    }

    private void validatePeriodBasic(Integer periodMonth, Integer periodYear) {
        if (periodMonth == null || periodMonth < 1 || periodMonth > 12) {
            throw new AppException(ErrorCode.VALIDATION_FAILED,
                    "Tháng của kỳ thanh toán phải từ 1 đến 12.", HttpStatus.BAD_REQUEST);
        }
        if (periodYear == null || periodYear < 2000 || periodYear > 2999) {
            throw new AppException(ErrorCode.VALIDATION_FAILED,
                    "Năm của kỳ thanh toán không hợp lệ.", HttpStatus.BAD_REQUEST);
        }
    }

    private AppException duplicatePeriod() {
        return new AppException(ErrorCode.INVOICE_PERIOD_EXISTS,
                "Hợp đồng này đã có hóa đơn cho kỳ đã chọn.", HttpStatus.CONFLICT);
    }

    /** Chuẩn hóa bộ lọc trạng thái; trả về null khi không lọc. */
    private String normalizeStatusFilter(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        String normalized = status.trim().toUpperCase(Locale.ROOT);
        if (!InvoiceStatus.ALL.contains(normalized)) {
            throw new AppException(ErrorCode.VALIDATION_FAILED,
                    "Trạng thái hóa đơn không hợp lệ.", HttpStatus.BAD_REQUEST);
        }
        return normalized;
    }

    private AppException invoiceStatusConflict(String message) {
        return new AppException(ErrorCode.INVOICE_STATUS_UPDATE_CONFLICT, message,
                HttpStatus.CONFLICT);
    }

    private AppException noChargeConfirmationRequired() {
        return new AppException(ErrorCode.UTILITY_BILL_NO_CHARGE_CONFIRMATION_REQUIRED,
                "Bản ghi điện nước của kỳ này tổng 0 nhưng chưa được xác nhận. "
                        + "Vui lòng xác nhận kỳ không phát sinh điện nước trước khi tạo hóa đơn.",
                HttpStatus.CONFLICT);
    }

    private AppException periodOutOfRange() {
        return new AppException(ErrorCode.VALIDATION_FAILED,
                "Kỳ thanh toán phải trong thời gian thuê của hợp đồng.", HttpStatus.BAD_REQUEST);
    }
}
