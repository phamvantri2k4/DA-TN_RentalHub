package rentalhub_be.services.impl;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rentalhub_be.common.constant.AccountStatus;
import rentalhub_be.common.constant.InvoiceStatus;
import rentalhub_be.common.constant.PostStatus;
import rentalhub_be.common.constant.RentalContractStatus;
import rentalhub_be.common.constant.RentalRequestStatus;
import rentalhub_be.common.constant.RoomStatus;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.dto.stats.DashboardStatsResponse;
import rentalhub_be.dto.stats.MonthlyRevenuePoint;
import rentalhub_be.dto.stats.OwnerStatsResponse;
import rentalhub_be.dto.stats.ReportPeriod;
import rentalhub_be.dto.stats.ReportStats;
import rentalhub_be.repository.HostelRepository;
import rentalhub_be.repository.InvoiceRepository;
import rentalhub_be.repository.PostRepository;
import rentalhub_be.repository.RentalContractRepository;
import rentalhub_be.repository.RentalRequestRepository;
import rentalhub_be.repository.RoomRepository;
import rentalhub_be.repository.UserRepository;
import rentalhub_be.repository.UtilityBillPaymentRepository;
import rentalhub_be.services.DashboardStatsService;

@Service
public class DashboardStatsServiceImpl implements DashboardStatsService {

    private final UserRepository userRepository;
    private final RoomRepository roomRepository;
    private final PostRepository postRepository;
    private final RentalContractRepository rentalContractRepository;
    private final InvoiceRepository invoiceRepository;
    private final RentalRequestRepository rentalRequestRepository;
    private final HostelRepository hostelRepository;
    private final UtilityBillPaymentRepository utilityBillPaymentRepository;

    public DashboardStatsServiceImpl(UserRepository userRepository,
            RoomRepository roomRepository, PostRepository postRepository,
            RentalContractRepository rentalContractRepository,
            InvoiceRepository invoiceRepository,
            RentalRequestRepository rentalRequestRepository,
            HostelRepository hostelRepository,
            UtilityBillPaymentRepository utilityBillPaymentRepository) {
        this.userRepository = userRepository;
        this.roomRepository = roomRepository;
        this.postRepository = postRepository;
        this.rentalContractRepository = rentalContractRepository;
        this.invoiceRepository = invoiceRepository;
        this.rentalRequestRepository = rentalRequestRepository;
        this.hostelRepository = hostelRepository;
        this.utilityBillPaymentRepository = utilityBillPaymentRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public DashboardStatsResponse getAdminStats() {
        return getAdminStats(null, null);
    }

    @Override
    @Transactional(readOnly = true)
    public DashboardStatsResponse getAdminStats(LocalDate from, LocalDate to) {
        ReportPeriod period = resolvePeriod(from, to);
        return new DashboardStatsResponse(
                buildUserStats(),
                buildRoomStats(),
                buildListingStats(),
                buildContractStats(),
                buildPaymentStats(),
                buildReport(null, period));
    }

    @Override
    @Transactional(readOnly = true)
    public OwnerStatsResponse getOwnerStats(Long ownerId) {
        return getOwnerStats(ownerId, null, null);
    }

    @Override
    @Transactional(readOnly = true)
    public OwnerStatsResponse getOwnerStats(Long ownerId, LocalDate from, LocalDate to) {
        ReportPeriod period = resolvePeriod(from, to);

        long pendingRentalRequests = rentalRequestRepository
                .countByRoom_Hostel_Owner_IdAndStatus(ownerId, RentalRequestStatus.PENDING);
        long unpaidInvoices = invoiceRepository
                .countByRentalContract_Owner_IdAndStatus(ownerId, InvoiceStatus.UNPAID);
        long overdueInvoices = invoiceRepository
                .countByRentalContract_Owner_IdAndStatus(ownerId, InvoiceStatus.OVERDUE);

        return new OwnerStatsResponse(
                hostelRepository.countByOwner_Id(ownerId),
                roomRepository.countByHostel_Owner_Id(ownerId),
                roomRepository.countByHostel_Owner_IdAndStatus(ownerId, RoomStatus.AVAILABLE),
                roomRepository.countByHostel_Owner_IdAndStatus(ownerId, RoomStatus.RENTED),
                postRepository.countByRoom_Hostel_Owner_Id(ownerId)
                        - postRepository.countByRoom_Hostel_Owner_IdAndStatus(ownerId, PostStatus.PUBLISHED),
                postRepository.countByRoom_Hostel_Owner_IdAndStatus(ownerId, PostStatus.PUBLISHED),
                rentalContractRepository.countByOwner_IdAndStatus(ownerId, RentalContractStatus.ACTIVE),
                pendingRentalRequests,
                outstandingOf(ownerId, unpaidInvoices, overdueInvoices),
                collectedOf(ownerId),
                buildReport(ownerId, period));
    }

    /**
     * Chuẩn hóa kỳ báo cáo: mặc định là tháng hiện tại (từ ngày 1 đến hôm nay).
     * {@code to} là ngày cuối cùng được tính, bao gồm cả ngày đó.
     */
    private ReportPeriod resolvePeriod(LocalDate from, LocalDate to) {
        LocalDate end = to != null ? to : LocalDate.now();
        LocalDate start = from != null ? from : end.withDayOfMonth(1);
        if (start.isAfter(end)) {
            throw new AppException(ErrorCode.VALIDATION_FAILED,
                    "Khoảng thời gian báo cáo không hợp lệ.", HttpStatus.BAD_REQUEST);
        }
        return new ReportPeriod(start, end);
    }

    /** Số liệu báo cáo theo kỳ: ownerId = null là toàn hệ thống (admin). */
    private ReportStats buildReport(Long ownerId, ReportPeriod period) {
        LocalDateTime from = period.from().atStartOfDay();
        LocalDateTime to = period.to().plusDays(1).atStartOfDay();

        BigDecimal collected = collectedInRange(ownerId, from, to);
        BigDecimal invoiced = nvl(invoiceRepository.sumIssuedAmountInRange(ownerId, from, to));
        BigDecimal outstanding = nvl(
                invoiceRepository.sumOutstandingIssuedInRange(ownerId, from, to));

        long paidInvoices = invoiceRepository.countIssuedInRangeByStatus(
                ownerId, InvoiceStatus.PAID, from, to);
        long unpaidInvoices = invoiceRepository.countIssuedInRangeByStatus(
                ownerId, InvoiceStatus.UNPAID, from, to);
        long overdueInvoices = invoiceRepository.countIssuedInRangeByStatus(
                ownerId, InvoiceStatus.OVERDUE, from, to);
        long newContracts = rentalContractRepository.countCreatedInRange(ownerId, from, to);
        long newRequests = rentalRequestRepository.countSentInRange(ownerId, from, to);
        long newUsers = ownerId == null
                ? userRepository.countByCreatedAtGreaterThanEqualAndCreatedAtLessThan(from, to)
                : 0;

        // Kỳ trước có cùng độ dài, kết thúc ngay trước ngày bắt đầu kỳ này.
        long days = ChronoUnit.DAYS.between(period.from(), period.to()) + 1;
        LocalDate previousToDate = period.from().minusDays(1);
        LocalDate previousFromDate = previousToDate.minusDays(Math.max(0, days - 1));
        LocalDateTime previousFrom = previousFromDate.atStartOfDay();
        LocalDateTime previousTo = previousToDate.plusDays(1).atStartOfDay();

        BigDecimal previousCollected = collectedInRange(ownerId, previousFrom, previousTo);
        BigDecimal previousInvoiced = nvl(
                invoiceRepository.sumIssuedAmountInRange(ownerId, previousFrom, previousTo));
        long previousNewContracts = rentalContractRepository.countCreatedInRange(
                ownerId, previousFrom, previousTo);
        long previousNewRequests = rentalRequestRepository.countSentInRange(
                ownerId, previousFrom, previousTo);
        long previousNewUsers = ownerId == null
                ? userRepository.countByCreatedAtGreaterThanEqualAndCreatedAtLessThan(
                        previousFrom, previousTo)
                : 0;

        return new ReportStats(period, collected, invoiced, outstanding,
                paidInvoices, unpaidInvoices, overdueInvoices,
                newContracts, newRequests, newUsers,
                previousCollected, previousInvoiced,
                previousNewContracts, previousNewRequests, previousNewUsers,
                buildMonthlyRevenue(ownerId, period.to()));
    }

    /**
     * Tiền thực nhận trong kỳ = tổng hóa đơn đã PAID theo ngày thanh toán +
     * các khoản thanh toán một phần của hóa đơn chưa PAID trong kỳ.
     */
    private BigDecimal collectedInRange(Long ownerId, LocalDateTime from, LocalDateTime to) {
        BigDecimal paidInvoices = nvl(invoiceRepository.sumPaidAmountInRange(
                ownerId, InvoiceStatus.PAID, from, to));
        BigDecimal partial = nvl(
                utilityBillPaymentRepository.sumPartialSuccessInRange(ownerId, from, to));
        return paidInvoices.add(partial);
    }

    /** Chuỗi 12 tháng gần nhất tính đến tháng của {@code endDate}. */
    private List<MonthlyRevenuePoint> buildMonthlyRevenue(Long ownerId, LocalDate endDate) {
        YearMonth endMonth = YearMonth.from(endDate);
        YearMonth startMonth = endMonth.minusMonths(11);
        LocalDateTime from = startMonth.atDay(1).atStartOfDay();
        LocalDateTime to = endMonth.plusMonths(1).atDay(1).atStartOfDay();

        Map<YearMonth, BigDecimal> collected = new HashMap<>();
        Map<YearMonth, BigDecimal> invoiced = new HashMap<>();
        addMonthly(collected, invoiceRepository.monthlyPaidAmountInRange(ownerId, from, to));
        addMonthly(collected,
                utilityBillPaymentRepository.monthlyPartialSuccessInRange(ownerId, from, to));
        addMonthly(invoiced, invoiceRepository.monthlyIssuedAmountInRange(ownerId, from, to));

        List<MonthlyRevenuePoint> points = new ArrayList<>(12);
        for (int i = 0; i < 12; i++) {
            YearMonth month = startMonth.plusMonths(i);
            points.add(new MonthlyRevenuePoint(
                    month.toString(),
                    collected.getOrDefault(month, BigDecimal.ZERO),
                    invoiced.getOrDefault(month, BigDecimal.ZERO)));
        }
        return points;
    }

    private void addMonthly(Map<YearMonth, BigDecimal> target, List<Object[]> rows) {
        if (rows == null) {
            return;
        }
        for (Object[] row : rows) {
            if (row == null || row.length < 3 || !(row[0] instanceof Number year)
                    || !(row[1] instanceof Number month)) {
                continue;
            }
            target.merge(YearMonth.of(year.intValue(), month.intValue()),
                    toBigDecimal(row[2]), BigDecimal::add);
        }
    }

    private BigDecimal nvl(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

    private BigDecimal toBigDecimal(Object value) {
        if (value instanceof BigDecimal decimal) {
            return decimal;
        }
        if (value instanceof Number number) {
            return BigDecimal.valueOf(number.doubleValue());
        }
        return BigDecimal.ZERO;
    }

    private DashboardStatsResponse.UserStats buildUserStats() {
        long total = userRepository.count();
        long admins = userRepository.countByAccount_Role("ADMIN");
        long owners = userRepository.countByAccount_Role("OWNER");
        long renters = userRepository.countByAccount_Role("RENTER");
        java.time.LocalDateTime startOfMonth = java.time.LocalDate.now().withDayOfMonth(1).atStartOfDay();
        long newThisMonth = userRepository.countByCreatedAtGreaterThanEqual(startOfMonth);
        return new DashboardStatsResponse.UserStats(
                total,
                userRepository.countByAccount_Status(AccountStatus.ACTIVE),
                userRepository.countByAccount_Status(AccountStatus.LOCKED),
                admins,
                owners,
                renters,
                newThisMonth);
    }

    private DashboardStatsResponse.RoomStats buildRoomStats() {
        long total = roomRepository.count();
        return new DashboardStatsResponse.RoomStats(
                total,
                roomRepository.countByStatus(RoomStatus.AVAILABLE),
                roomRepository.countByStatus(RoomStatus.RENTED),
                roomRepository.countByStatus(RoomStatus.UNAVAILABLE));
    }

    private DashboardStatsResponse.ListingStats buildListingStats() {
        long total = postRepository.count();
        return new DashboardStatsResponse.ListingStats(
                total,
                postRepository.countByStatus(PostStatus.PENDING_REVIEW),
                postRepository.countByStatus(PostStatus.PUBLISHED),
                postRepository.countByStatus(PostStatus.RENTED),
                postRepository.countByStatus(PostStatus.HIDDEN),
                postRepository.countByStatus(PostStatus.REJECTED));
    }

    private DashboardStatsResponse.ContractStats buildContractStats() {
        long total = rentalContractRepository.count();
        return new DashboardStatsResponse.ContractStats(
                total,
                rentalContractRepository.countByStatus(RentalContractStatus.DRAFT),
                rentalContractRepository.countByStatus(RentalContractStatus.PENDING_SIGNATURE),
                rentalContractRepository.countByStatus(RentalContractStatus.ACTIVE),
                rentalContractRepository.countByStatus(RentalContractStatus.COMPLETED),
                rentalContractRepository.countByStatus(RentalContractStatus.CANCELLED),
                rentalContractRepository.countByStatus(RentalContractStatus.TERMINATED));
    }

    private DashboardStatsResponse.PaymentStats buildPaymentStats() {
        long unpaid = invoiceRepository.countByStatus(InvoiceStatus.UNPAID);
        long overdue = invoiceRepository.countByStatus(InvoiceStatus.OVERDUE);
        return new DashboardStatsResponse.PaymentStats(
                invoiceRepository.countByStatus(InvoiceStatus.PENDING_UTILITY),
                unpaid,
                invoiceRepository.countByStatus(InvoiceStatus.PAID),
                overdue,
                collectedSystem(),
                outstandingSystem(unpaid, overdue));
    }

    private BigDecimal collectedOf(Long ownerId) {
        BigDecimal paidTotal = sumInvoiceTotalByOwnerAndStatus(ownerId, InvoiceStatus.PAID);
        BigDecimal partial = utilityBillPaymentRepository.sumPartialSuccessAmountByOwnerId(ownerId);
        BigDecimal combined = paidTotal.add(partial != null ? partial : BigDecimal.ZERO);
        BigDecimal ledgerTotal = utilityBillPaymentRepository.sumSuccessAmountByOwnerId(ownerId);
        return combined.max(ledgerTotal != null ? ledgerTotal : BigDecimal.ZERO);
    }

    private BigDecimal collectedSystem() {
        BigDecimal paidTotal = sumInvoiceTotalByStatus(InvoiceStatus.PAID);
        BigDecimal partial = utilityBillPaymentRepository.sumPartialSuccessAmount();
        BigDecimal combined = paidTotal.add(partial != null ? partial : BigDecimal.ZERO);
        BigDecimal ledgerTotal = utilityBillPaymentRepository.sumSuccessAmount();
        return combined.max(ledgerTotal != null ? ledgerTotal : BigDecimal.ZERO);
    }

    /** Công nợ toàn hệ thống: cộng trực tiếp tổng các hóa đơn chưa thanh toán. */
    private BigDecimal outstandingSystem(long unpaid, long overdue) {
        if (unpaid + overdue == 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal unpaidTotal = sumInvoiceTotalByStatus(InvoiceStatus.UNPAID);
        BigDecimal overdueTotal = sumInvoiceTotalByStatus(InvoiceStatus.OVERDUE);
        return unpaidTotal.add(overdueTotal);
    }

    private BigDecimal outstandingOf(Long ownerId, long unpaid, long overdue) {
        if (unpaid + overdue == 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal unpaidTotal = sumInvoiceTotalByOwnerAndStatus(ownerId, InvoiceStatus.UNPAID);
        BigDecimal overdueTotal = sumInvoiceTotalByOwnerAndStatus(ownerId, InvoiceStatus.OVERDUE);
        return unpaidTotal.add(overdueTotal);
    }

    private BigDecimal sumInvoiceTotalByStatus(String status) {
        return invoiceRepository.findByStatus(status).stream()
                .map(invoice -> invoice.getTotalAmount() == null
                        ? BigDecimal.ZERO
                        : invoice.getTotalAmount())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal sumInvoiceTotalByOwnerAndStatus(Long ownerId, String status) {
        return invoiceRepository.findByRentalContract_Owner_IdAndStatus(ownerId, status).stream()
                .map(invoice -> invoice.getTotalAmount() == null
                        ? BigDecimal.ZERO
                        : invoice.getTotalAmount())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
