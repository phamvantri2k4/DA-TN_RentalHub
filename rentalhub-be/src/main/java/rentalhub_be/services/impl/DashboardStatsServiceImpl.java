package rentalhub_be.services.impl;

import java.math.BigDecimal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rentalhub_be.common.constant.AccountStatus;
import rentalhub_be.common.constant.InvoiceStatus;
import rentalhub_be.common.constant.PostStatus;
import rentalhub_be.common.constant.RentalContractStatus;
import rentalhub_be.common.constant.RentalRequestStatus;
import rentalhub_be.common.constant.RoomStatus;
import rentalhub_be.dto.stats.DashboardStatsResponse;
import rentalhub_be.dto.stats.OwnerStatsResponse;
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
        return new DashboardStatsResponse(
                buildUserStats(),
                buildRoomStats(),
                buildListingStats(),
                buildContractStats(),
                buildPaymentStats());
    }

    @Override
    @Transactional(readOnly = true)
    public OwnerStatsResponse getOwnerStats(Long ownerId) {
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
                collectedOf(ownerId));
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
