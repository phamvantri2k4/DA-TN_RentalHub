package rentalhub_be.services.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.dto.utility.CalculateUtilityBillRequest;
import rentalhub_be.dto.utility.UtilityBillCalculationContext;
import rentalhub_be.dto.utility.UtilityBillResponse;
import rentalhub_be.entities.Hostel;
import rentalhub_be.entities.Room;
import rentalhub_be.entities.User;
import rentalhub_be.entities.UtilityBill;
import rentalhub_be.mapper.UtilityBillMapper;
import rentalhub_be.repository.UtilityBillRepository;
import rentalhub_be.services.RoomService;

class UtilityBillServiceImplTest {

    private static final Long OWNER_ID = 1L;
    private static final Long ROOM_ID = 9L;

    private UtilityBillRepository utilityBillRepository;
    private RoomService roomService;
    private UtilityBillMapper utilityBillMapper;
    private UtilityBillServiceImpl utilityBillService;

    @BeforeEach
    void setUp() {
        utilityBillRepository = org.mockito.Mockito.mock(UtilityBillRepository.class);
        roomService = org.mockito.Mockito.mock(RoomService.class);
        utilityBillMapper = org.mockito.Mockito.mock(UtilityBillMapper.class);
        utilityBillService = new UtilityBillServiceImpl(
                utilityBillRepository, roomService, utilityBillMapper);
    }

    private Room room() {
        User owner = new User();
        owner.setId(OWNER_ID);
        Hostel hostel = new Hostel();
        hostel.setId(5L);
        hostel.setOwner(owner);
        Room room = new Room();
        room.setId(ROOM_ID);
        room.setHostel(hostel);
        room.setName("Phòng 101");
        return room;
    }

    private UtilityBillResponse responseOf(UtilityBill bill) {
        return new UtilityBillResponse(
                bill.getId(), ROOM_ID, "Phòng 101", "Nhà trọ An",
                bill.getPeriodMonth(), bill.getPeriodYear(),
                bill.getPreviousElectricityIndex(), bill.getCurrentElectricityIndex(),
                bill.getElectricityUnitPrice(), bill.getWaterUnitPrice(),
                bill.getTenantCount(), bill.getElectricityAmount(),
                bill.getWaterAmount(), bill.getTotalAmount(),
                bill.getCreatedAt(), bill.getUpdatedAt());
    }

    @Test
    void calculateAndSaveBill_firstPeriod_computesAmountsAndSaves() {
        Room room = room();
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), any())).thenReturn(room);
        when(roomService.countActiveRoomTenants(eq(ROOM_ID))).thenReturn(3);
        when(utilityBillRepository.existsByRoom_IdAndPeriodYearAndPeriodMonth(eq(ROOM_ID), eq(2026), eq(10)))
                .thenReturn(false);
        when(utilityBillRepository.saveAndFlush(any(UtilityBill.class))).thenAnswer(invocation -> {
            UtilityBill saved = invocation.getArgument(0);
            saved.setId(77L);
            saved.setCreatedAt(LocalDateTime.now());
            return saved;
        });
        when(utilityBillMapper.toResponse(any(UtilityBill.class)))
                .thenAnswer(invocation -> responseOf(invocation.getArgument(0)));

        UtilityBillResponse result = utilityBillService.calculateAndSaveBill(
                OWNER_ID, ROOM_ID, new CalculateUtilityBillRequest(
                        10, 2026,
                        new BigDecimal("100"), new BigDecimal("150"),
                        new BigDecimal("3500"), new BigDecimal("50000")));

        assertEquals(0, result.electricityAmount().compareTo(new BigDecimal("175000")));
        assertEquals(0, result.waterAmount().compareTo(new BigDecimal("150000")));
        assertEquals(0, result.totalAmount().compareTo(new BigDecimal("325000")));
        assertEquals(3, result.tenantCount());

        ArgumentCaptor<UtilityBill> captor = ArgumentCaptor.forClass(UtilityBill.class);
        verify(utilityBillRepository).saveAndFlush(captor.capture());
        assertEquals(0, captor.getValue().getPreviousElectricityIndex()
                .compareTo(new BigDecimal("100")));
        assertEquals(10, captor.getValue().getPeriodMonth());
        assertEquals(2026, captor.getValue().getPeriodYear());
        assertEquals(OWNER_ID, captor.getValue().getOwner().getId());
    }

    @Test
    void calculateAndSaveBill_nextPeriod_usesLastSavedIndexWhenPreviousOmitted() {
        Room room = room();
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), any())).thenReturn(room);
        when(roomService.countActiveRoomTenants(eq(ROOM_ID))).thenReturn(2);
        when(utilityBillRepository.existsByRoom_IdAndPeriodYearAndPeriodMonth(ROOM_ID, 2026, 11))
                .thenReturn(false);

        UtilityBill last = new UtilityBill();
        last.setPeriodMonth(10);
        last.setPeriodYear(2026);
        last.setCurrentElectricityIndex(new BigDecimal("150"));
        when(utilityBillRepository.findFirstByRoom_IdOrderByPeriodYearDescPeriodMonthDescIdDesc(
                ROOM_ID)).thenReturn(Optional.of(last));

        when(utilityBillRepository.saveAndFlush(any(UtilityBill.class))).thenAnswer(invocation -> {
            UtilityBill saved = invocation.getArgument(0);
            saved.setId(78L);
            return saved;
        });
        when(utilityBillMapper.toResponse(any(UtilityBill.class)))
                .thenAnswer(invocation -> responseOf(invocation.getArgument(0)));

        // Chủ trọ không nhập chỉ số tháng trước — hệ thống tự lấy 150 từ kỳ trước.
        UtilityBillResponse result = utilityBillService.calculateAndSaveBill(
                OWNER_ID, ROOM_ID, new CalculateUtilityBillRequest(
                        11, 2026, null, new BigDecimal("180"),
                        new BigDecimal("3500"), new BigDecimal("60000")));

        assertEquals(0, result.previousElectricityIndex().compareTo(new BigDecimal("150")));
        assertEquals(0, result.electricityAmount().compareTo(new BigDecimal("105000")));
        assertEquals(0, result.waterAmount().compareTo(new BigDecimal("120000")));
    }

    @Test
    void calculateAndSaveBill_duplicatePeriod_conflict() {
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), any())).thenReturn(room());
        when(utilityBillRepository.existsByRoom_IdAndPeriodYearAndPeriodMonth(eq(ROOM_ID), eq(2026), eq(10)))
                .thenReturn(true);

        AppException exception = assertThrows(AppException.class,
                () -> utilityBillService.calculateAndSaveBill(OWNER_ID, ROOM_ID,
                        new CalculateUtilityBillRequest(10, 2026,
                                new BigDecimal("100"), new BigDecimal("150"),
                                new BigDecimal("3500"), new BigDecimal("50000"))));

        assertEquals(ErrorCode.UTILITY_BILL_PERIOD_EXISTS, exception.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, exception.getHttpStatus());
    }

    @Test
    void calculateAndSaveBill_currentIndexBelowPrevious_conflict() {
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), any())).thenReturn(room());
        when(roomService.countActiveRoomTenants(eq(ROOM_ID))).thenReturn(2);
        when(utilityBillRepository.existsByRoom_IdAndPeriodYearAndPeriodMonth(eq(ROOM_ID), eq(2026), eq(10)))
                .thenReturn(false);
        when(utilityBillRepository.findFirstByRoom_IdOrderByPeriodYearDescPeriodMonthDescIdDesc(
                ROOM_ID)).thenReturn(Optional.empty());

        AppException exception = assertThrows(AppException.class,
                () -> utilityBillService.calculateAndSaveBill(OWNER_ID, ROOM_ID,
                        new CalculateUtilityBillRequest(10, 2026,
                                new BigDecimal("200"), new BigDecimal("150"),
                                new BigDecimal("3500"), new BigDecimal("50000"))));

        assertEquals(ErrorCode.UTILITY_BILL_INDEX_CONFLICT, exception.getErrorCode());
        assertEquals(HttpStatus.BAD_REQUEST, exception.getHttpStatus());
    }

    @Test
    void calculateAndSaveBill_firstPeriodWithoutPreviousIndex_badRequest() {
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), any())).thenReturn(room());
        when(roomService.countActiveRoomTenants(eq(ROOM_ID))).thenReturn(2);
        when(utilityBillRepository.existsByRoom_IdAndPeriodYearAndPeriodMonth(eq(ROOM_ID), eq(2026), eq(10)))
                .thenReturn(false);
        when(utilityBillRepository.findFirstByRoom_IdOrderByPeriodYearDescPeriodMonthDescIdDesc(
                ROOM_ID)).thenReturn(Optional.empty());

        AppException exception = assertThrows(AppException.class,
                () -> utilityBillService.calculateAndSaveBill(OWNER_ID, ROOM_ID,
                        new CalculateUtilityBillRequest(10, 2026, null,
                                new BigDecimal("150"),
                                new BigDecimal("3500"), new BigDecimal("50000"))));

        assertEquals(ErrorCode.UTILITY_BILL_PREVIOUS_INDEX_REQUIRED, exception.getErrorCode());
        assertEquals(HttpStatus.BAD_REQUEST, exception.getHttpStatus());
    }

    @Test
    void calculateAndSaveBill_noActiveTenant_conflict() {
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), any())).thenReturn(room());
        when(roomService.countActiveRoomTenants(eq(ROOM_ID))).thenReturn(0);
        when(utilityBillRepository.existsByRoom_IdAndPeriodYearAndPeriodMonth(eq(ROOM_ID), eq(2026), eq(10)))
                .thenReturn(false);
        when(utilityBillRepository.findFirstByRoom_IdOrderByPeriodYearDescPeriodMonthDescIdDesc(
                ROOM_ID)).thenReturn(Optional.empty());

        AppException exception = assertThrows(AppException.class,
                () -> utilityBillService.calculateAndSaveBill(OWNER_ID, ROOM_ID,
                        new CalculateUtilityBillRequest(10, 2026,
                                new BigDecimal("100"), new BigDecimal("150"),
                                new BigDecimal("3500"), new BigDecimal("50000"))));

        assertEquals(ErrorCode.UTILITY_BILL_NO_ACTIVE_TENANT, exception.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, exception.getHttpStatus());
    }

    @Test
    void calculateAndSaveBill_roomNotOwned_forbidden() {
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), any()))
                .thenThrow(new AppException(ErrorCode.AUTH_FORBIDDEN,
                        "Bạn không có quyền tính điện nước cho phòng này.", HttpStatus.FORBIDDEN));

        AppException exception = assertThrows(AppException.class,
                () -> utilityBillService.calculateAndSaveBill(OWNER_ID, ROOM_ID,
                        new CalculateUtilityBillRequest(10, 2026,
                                new BigDecimal("100"), new BigDecimal("150"),
                                new BigDecimal("3500"), new BigDecimal("50000"))));

        assertEquals(ErrorCode.AUTH_FORBIDDEN, exception.getErrorCode());
    }

    @Test
    void previewBill_returnsAmountsWithoutSaving() {
        Room room = room();
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), any())).thenReturn(room);
        when(roomService.countActiveRoomTenants(eq(ROOM_ID))).thenReturn(2);
        when(utilityBillRepository.findFirstByRoom_IdOrderByPeriodYearDescPeriodMonthDescIdDesc(
                ROOM_ID)).thenReturn(Optional.empty());
        when(utilityBillMapper.toResponse(any(UtilityBill.class)))
                .thenAnswer(invocation -> responseOf(invocation.getArgument(0)));

        UtilityBillResponse result = utilityBillService.previewBill(
                OWNER_ID, ROOM_ID, new CalculateUtilityBillRequest(
                        10, 2026, new BigDecimal("100"), new BigDecimal("160"),
                        new BigDecimal("3000"), new BigDecimal("40000")));

        assertEquals(0, result.electricityAmount().compareTo(new BigDecimal("180000")));
        assertEquals(0, result.waterAmount().compareTo(new BigDecimal("80000")));
        assertEquals(0, result.totalAmount().compareTo(new BigDecimal("260000")));
        assertNull(result.id());
        assertNotNull(result.totalAmount());
        verify(utilityBillRepository, org.mockito.Mockito.never())
                .saveAndFlush(any(UtilityBill.class));
    }

    @Test
    void getBillHistory_returnsMappedHistory() {
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), any())).thenReturn(room());

        UtilityBill last = new UtilityBill();
        last.setPeriodMonth(9);
        last.setPeriodYear(2026);
        last.setCurrentElectricityIndex(new BigDecimal("100"));
        when(utilityBillRepository.findByRoom_IdOrderByPeriodYearDescPeriodMonthDescIdDesc(ROOM_ID))
                .thenReturn(java.util.List.of(last));
        when(utilityBillMapper.toResponse(any(UtilityBill.class)))
                .thenAnswer(invocation -> responseOf(invocation.getArgument(0)));

        var result = utilityBillService.getBillHistory(OWNER_ID, ROOM_ID);

        assertEquals(1, result.size());
    }

    @Test
    void getCalculationContext_returnsLastIndexAndTenantCount() {
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), any())).thenReturn(room());

        UtilityBill last = new UtilityBill();
        last.setPeriodMonth(9);
        last.setPeriodYear(2026);
        last.setCurrentElectricityIndex(new BigDecimal("120"));
        when(utilityBillRepository.findFirstByRoom_IdOrderByPeriodYearDescPeriodMonthDescIdDesc(
                ROOM_ID)).thenReturn(Optional.of(last));
        when(roomService.countActiveRoomTenants(eq(ROOM_ID))).thenReturn(3);

        UtilityBillCalculationContext context = utilityBillService.getCalculationContext(
                OWNER_ID, ROOM_ID);

        assertEquals(2026L, context.lastPeriodYear());
        assertEquals(9, context.lastPeriodMonth());
        assertEquals(0, context.lastElectricityIndex().compareTo(new BigDecimal("120")));
        assertEquals(3, context.currentTenantCount());
    }

    @Test
    void getCalculationContext_firstPeriod_hasNullLastPeriod() {
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), any())).thenReturn(room());
        when(utilityBillRepository.findFirstByRoom_IdOrderByPeriodYearDescPeriodMonthDescIdDesc(
                ROOM_ID)).thenReturn(Optional.empty());
        when(roomService.countActiveRoomTenants(eq(ROOM_ID))).thenReturn(1);

        UtilityBillCalculationContext context = utilityBillService.getCalculationContext(
                OWNER_ID, ROOM_ID);

        assertNull(context.lastPeriodYear());
        assertNull(context.lastPeriodMonth());
        assertNull(context.lastElectricityIndex());
        assertEquals(1, context.currentTenantCount());
    }
}
