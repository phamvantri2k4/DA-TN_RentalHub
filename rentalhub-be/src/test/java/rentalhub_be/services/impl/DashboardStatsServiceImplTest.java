package rentalhub_be.services.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import rentalhub_be.common.constant.InvoiceStatus;
import rentalhub_be.entities.Invoice;
import rentalhub_be.repository.HostelRepository;
import rentalhub_be.repository.InvoiceRepository;
import rentalhub_be.repository.PostRepository;
import rentalhub_be.repository.RentalContractRepository;
import rentalhub_be.repository.RentalRequestRepository;
import rentalhub_be.repository.RoomRepository;
import rentalhub_be.repository.UserRepository;
import rentalhub_be.repository.UtilityBillPaymentRepository;

class DashboardStatsServiceImplTest {

    private static final Long OWNER_ID = 7L;

    private UserRepository userRepository;
    private RoomRepository roomRepository;
    private PostRepository postRepository;
    private RentalContractRepository rentalContractRepository;
    private InvoiceRepository invoiceRepository;
    private RentalRequestRepository rentalRequestRepository;
    private HostelRepository hostelRepository;
    private UtilityBillPaymentRepository utilityBillPaymentRepository;
    private DashboardStatsServiceImpl dashboardStatsService;

    @BeforeEach
    void setUp() {
        userRepository = Mockito.mock(UserRepository.class);
        roomRepository = Mockito.mock(RoomRepository.class);
        postRepository = Mockito.mock(PostRepository.class);
        rentalContractRepository = Mockito.mock(RentalContractRepository.class);
        invoiceRepository = Mockito.mock(InvoiceRepository.class);
        rentalRequestRepository = Mockito.mock(RentalRequestRepository.class);
        hostelRepository = Mockito.mock(HostelRepository.class);
        utilityBillPaymentRepository = Mockito.mock(UtilityBillPaymentRepository.class);
        dashboardStatsService = new DashboardStatsServiceImpl(userRepository, roomRepository,
                postRepository, rentalContractRepository, invoiceRepository,
                rentalRequestRepository, hostelRepository, utilityBillPaymentRepository);
    }

    @Test
    void getAdminStats_countsUsersByRoleAndStatus() {
        when(userRepository.count()).thenReturn(10L);
        when(userRepository.countByAccount_Role("ADMIN")).thenReturn(1L);
        when(userRepository.countByAccount_Role("OWNER")).thenReturn(3L);
        when(userRepository.countByAccount_Role("RENTER")).thenReturn(6L);
        when(userRepository.countByAccount_Status("ACTIVE")).thenReturn(9L);
        when(userRepository.countByAccount_Status("LOCKED")).thenReturn(1L);
        when(userRepository.countByCreatedAtGreaterThanEqual(Mockito.any())).thenReturn(4L);
        when(roomRepository.count()).thenReturn(20L);
        when(roomRepository.countByStatus("AVAILABLE")).thenReturn(12L);
        when(roomRepository.countByStatus("RENTED")).thenReturn(7L);
        when(roomRepository.countByStatus("UNAVAILABLE")).thenReturn(1L);
        when(postRepository.count()).thenReturn(15L);
        when(postRepository.countByStatus("PENDING_REVIEW")).thenReturn(2L);
        when(postRepository.countByStatus("PUBLISHED")).thenReturn(9L);
        when(postRepository.countByStatus("RENTED")).thenReturn(3L);
        when(postRepository.countByStatus("HIDDEN")).thenReturn(1L);
        when(postRepository.countByStatus("REJECTED")).thenReturn(0L);
        when(rentalContractRepository.count()).thenReturn(8L);
        when(rentalContractRepository.countByStatus("ACTIVE")).thenReturn(5L);
        when(invoiceRepository.countByStatus(InvoiceStatus.UNPAID)).thenReturn(2L);
        when(invoiceRepository.countByStatus(InvoiceStatus.OVERDUE)).thenReturn(1L);
        when(invoiceRepository.findByStatus(InvoiceStatus.UNPAID)).thenReturn(List.of());
        when(invoiceRepository.findByStatus(InvoiceStatus.OVERDUE)).thenReturn(List.of());
        when(utilityBillPaymentRepository.sumSuccessAmount()).thenReturn(new BigDecimal("5000000"));

        var stats = dashboardStatsService.getAdminStats();

        assertEquals(10L, stats.users().total());
        assertEquals(1L, stats.users().admins());
        assertEquals(3L, stats.users().owners());
        assertEquals(6L, stats.users().renters());
        assertEquals(9L, stats.users().active());
        assertEquals(1L, stats.users().locked());
        assertEquals(4L, stats.users().newThisMonth());
        assertEquals(20L, stats.rooms().total());
        assertEquals(12L, stats.rooms().available());
        assertEquals(7L, stats.rooms().rented());
        assertEquals(1L, stats.rooms().unavailable());
        assertEquals(15L, stats.listings().total());
        assertEquals(9L, stats.listings().published());
        assertEquals(2L, stats.listings().pendingReview());
        assertEquals(8L, stats.contracts().total());
        assertEquals(5L, stats.contracts().active());
        assertEquals(2L, stats.payments().unpaidInvoices());
        assertEquals(1L, stats.payments().overdueInvoices());
        assertEquals(0, BigDecimal.ZERO.compareTo(stats.payments().outstandingAmount()));
        assertEquals(0, new BigDecimal("5000000").compareTo(stats.payments().collectedAmount()));
    }

    @Test
    void getAdminStats_sumsOutstandingFromUnpaidAndOverdueInvoices() {
        when(roomRepository.count()).thenReturn(0L);
        when(postRepository.count()).thenReturn(0L);
        when(rentalContractRepository.count()).thenReturn(0L);
        when(invoiceRepository.countByStatus(InvoiceStatus.UNPAID)).thenReturn(1L);
        when(invoiceRepository.countByStatus(InvoiceStatus.OVERDUE)).thenReturn(1L);

        Invoice unpaid = new Invoice();
        unpaid.setTotalAmount(new BigDecimal("1200000"));
        Invoice overdue = new Invoice();
        overdue.setTotalAmount(new BigDecimal("800000"));
        Invoice noTotal = new Invoice();
        when(invoiceRepository.findByStatus(InvoiceStatus.UNPAID))
                .thenReturn(List.of(unpaid, noTotal));
        when(invoiceRepository.findByStatus(InvoiceStatus.OVERDUE)).thenReturn(List.of(overdue));

        var stats = dashboardStatsService.getAdminStats();

        // Hóa đơn không có totalAmount tính như 0, không làm lỗi cộng dồn.
        assertEquals(0, new BigDecimal("2000000").compareTo(stats.payments().outstandingAmount()));
    }

    @Test
    void getOwnerStats_countsOnlyOwnerScopedData() {
        when(hostelRepository.countByOwner_Id(OWNER_ID)).thenReturn(2L);
        when(roomRepository.countByHostel_Owner_Id(OWNER_ID)).thenReturn(10L);
        when(roomRepository.countByHostel_Owner_IdAndStatus(OWNER_ID, "AVAILABLE")).thenReturn(4L);
        when(roomRepository.countByHostel_Owner_IdAndStatus(OWNER_ID, "RENTED")).thenReturn(6L);
        when(postRepository.countByRoom_Hostel_Owner_Id(OWNER_ID)).thenReturn(7L);
        when(postRepository.countByRoom_Hostel_Owner_IdAndStatus(OWNER_ID, "PUBLISHED")).thenReturn(5L);
        when(rentalContractRepository.countByOwner_IdAndStatus(OWNER_ID, "ACTIVE")).thenReturn(3L);
        when(rentalRequestRepository.countByRoom_Hostel_Owner_IdAndStatus(OWNER_ID, "PENDING")).thenReturn(2L);
        when(invoiceRepository.countByRentalContract_Owner_IdAndStatus(OWNER_ID, InvoiceStatus.UNPAID))
                .thenReturn(1L);
        when(invoiceRepository.countByRentalContract_Owner_IdAndStatus(OWNER_ID, InvoiceStatus.OVERDUE))
                .thenReturn(1L);
        Invoice unpaid = new Invoice();
        unpaid.setTotalAmount(new BigDecimal("300000"));
        when(invoiceRepository.findByRentalContract_Owner_IdAndStatus(OWNER_ID, InvoiceStatus.UNPAID))
                .thenReturn(List.of(unpaid));
        when(invoiceRepository.findByRentalContract_Owner_IdAndStatus(OWNER_ID, InvoiceStatus.OVERDUE))
                .thenReturn(List.of());
        when(utilityBillPaymentRepository.sumSuccessAmountByOwnerId(OWNER_ID))
                .thenReturn(new BigDecimal("1500000"));

        var stats = dashboardStatsService.getOwnerStats(OWNER_ID);

        assertEquals(2L, stats.hostels());
        assertEquals(10L, stats.rooms());
        assertEquals(4L, stats.availableRooms());
        assertEquals(6L, stats.rentedRooms());
        assertEquals(2L, stats.unpublishedListings());
        assertEquals(5L, stats.publishedListings());
        assertEquals(3L, stats.activeContracts());
        assertEquals(2L, stats.pendingRentalRequests());
        assertEquals(0, new BigDecimal("300000").compareTo(stats.outstandingInvoices()));
        assertEquals(0, new BigDecimal("1500000").compareTo(stats.collectedPayments()));
    }

    @Test
    void getOwnerStats_buildsReportForCurrentMonthByDefault() {
        LocalDate today = LocalDate.now();

        var stats = dashboardStatsService.getOwnerStats(OWNER_ID);

        assertNotNull(stats.report());
        assertEquals(today.withDayOfMonth(1), stats.report().period().from());
        assertEquals(today, stats.report().period().to());
        assertEquals(12, stats.report().monthlyRevenue().size());
        assertEquals(YearMonth.from(today).toString(),
                stats.report().monthlyRevenue().get(11).month());
    }

    @Test
    void getOwnerStats_usesRequestedReportPeriod() {
        LocalDate from = LocalDate.of(2026, 3, 1);
        LocalDate to = LocalDate.of(2026, 3, 31);

        var stats = dashboardStatsService.getOwnerStats(OWNER_ID, from, to);

        assertNotNull(stats.report());
        assertEquals(from, stats.report().period().from());
        assertEquals(to, stats.report().period().to());
    }
}
