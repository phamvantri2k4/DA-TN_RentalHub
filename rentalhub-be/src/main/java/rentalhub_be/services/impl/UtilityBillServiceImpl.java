package rentalhub_be.services.impl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.dto.utility.CalculateUtilityBillRequest;
import rentalhub_be.dto.utility.UtilityBillCalculationContext;
import rentalhub_be.dto.utility.UtilityBillResponse;
import rentalhub_be.entities.Room;
import rentalhub_be.entities.UtilityBill;
import rentalhub_be.mapper.UtilityBillMapper;
import rentalhub_be.repository.UtilityBillRepository;
import rentalhub_be.services.RoomService;
import rentalhub_be.services.UtilityBillService;

@Service
public class UtilityBillServiceImpl implements UtilityBillService {

    private static final int MONEY_SCALE = 2;
    private static final String FORBIDDEN_MESSAGE = "Bạn không có quyền tính điện nước cho phòng này.";

    private final UtilityBillRepository utilityBillRepository;
    private final RoomService roomService;
    private final UtilityBillMapper utilityBillMapper;

    public UtilityBillServiceImpl(UtilityBillRepository utilityBillRepository,
            RoomService roomService, UtilityBillMapper utilityBillMapper) {
        this.utilityBillRepository = utilityBillRepository;
        this.roomService = roomService;
        this.utilityBillMapper = utilityBillMapper;
    }

    @Override
    @Transactional
    public UtilityBillResponse calculateAndSaveBill(
            Long ownerId, Long roomId, CalculateUtilityBillRequest request) {
        Room room = roomService.getOwnedRoom(ownerId, roomId, FORBIDDEN_MESSAGE);

        if (utilityBillRepository.existsByRoom_IdAndPeriodYearAndPeriodMonth(
                roomId, request.periodYear(), request.periodMonth())) {
            throw new AppException(ErrorCode.UTILITY_BILL_PERIOD_EXISTS,
                    "Phòng này đã có bản ghi tính điện nước cho kỳ đã chọn. Vui lòng chọn kỳ khác.",
                    HttpStatus.CONFLICT);
        }

        UtilityBill bill = buildBill(room, roomId, request);
        bill.setUpdatedAt(LocalDateTime.now());
        UtilityBill saved = utilityBillRepository.saveAndFlush(bill);
        return utilityBillMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public UtilityBillResponse previewBill(
            Long ownerId, Long roomId, CalculateUtilityBillRequest request) {
        Room room = roomService.getOwnedRoom(ownerId, roomId, FORBIDDEN_MESSAGE);
        UtilityBill draft = buildBill(room, roomId, request);
        return utilityBillMapper.toResponse(draft);
    }

    @Override
    @Transactional(readOnly = true)
    public List<UtilityBillResponse> getBillHistory(Long ownerId, Long roomId) {
        roomService.getOwnedRoom(ownerId, roomId,
                "Bạn không có quyền xem lịch sử điện nước của phòng này.");
        return utilityBillRepository
                .findByRoom_IdOrderByPeriodYearDescPeriodMonthDescIdDesc(roomId).stream()
                .map(utilityBillMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public UtilityBillCalculationContext getCalculationContext(Long ownerId, Long roomId) {
        roomService.getOwnedRoom(ownerId, roomId, FORBIDDEN_MESSAGE);

        UtilityBill last = utilityBillRepository
                .findFirstByRoom_IdOrderByPeriodYearDescPeriodMonthDescIdDesc(roomId)
                .orElse(null);

        return new UtilityBillCalculationContext(
                last == null ? null : Long.valueOf(last.getPeriodYear()),
                last == null ? null : last.getPeriodMonth(),
                last == null ? null : last.getCurrentElectricityIndex(),
                roomService.countActiveRoomTenants(roomId));
    }

    /** Chỉ số đầu kỳ: kỳ đầu tiên chủ trọ phải nhập; từ kỳ sau tự lấy từ kỳ gần nhất. */
    private BigDecimal resolvePreviousIndex(Long roomId, CalculateUtilityBillRequest request) {
        if (request.previousElectricityIndex() != null) {
            return request.previousElectricityIndex();
        }
        return utilityBillRepository
                .findFirstByRoom_IdOrderByPeriodYearDescPeriodMonthDescIdDesc(roomId)
                .map(UtilityBill::getCurrentElectricityIndex)
                .orElseThrow(() -> new AppException(
                        ErrorCode.UTILITY_BILL_PREVIOUS_INDEX_REQUIRED,
                        "Đây là lần tính đầu tiên của phòng. Vui lòng nhập cả chỉ số điện tháng trước.",
                        HttpStatus.BAD_REQUEST));
    }

    private UtilityBill buildBill(
            Room room, Long roomId, CalculateUtilityBillRequest request) {
        BigDecimal previousIndex = resolvePreviousIndex(roomId, request);
        BigDecimal currentIndex = request.currentElectricityIndex();
        if (currentIndex.compareTo(previousIndex) < 0) {
            throw new AppException(ErrorCode.UTILITY_BILL_INDEX_CONFLICT,
                    "Chỉ số điện cuối kỳ không được nhỏ hơn chỉ số đầu kỳ.",
                    HttpStatus.BAD_REQUEST);
        }

        // Số người tính tiền nước được chốt tại thời điểm tính theo người đang thuê.
        int tenantCount = roomService.countActiveRoomTenants(roomId);
        if (tenantCount <= 0) {
            throw new AppException(ErrorCode.UTILITY_BILL_NO_ACTIVE_TENANT,
                    "Phòng chưa có người thuê đang ở nên không thể tính tiền nước.",
                    HttpStatus.CONFLICT);
        }

        BigDecimal consumption = currentIndex.subtract(previousIndex);
        BigDecimal electricityAmount = consumption.multiply(request.electricityUnitPrice())
                .setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        BigDecimal waterAmount = request.waterUnitPrice()
                .multiply(BigDecimal.valueOf(tenantCount))
                .setScale(MONEY_SCALE, RoundingMode.HALF_UP);

        UtilityBill bill = new UtilityBill();
        bill.setRoom(room);
        bill.setOwner(room.getHostel().getOwner());
        bill.setPeriodMonth(request.periodMonth());
        bill.setPeriodYear(request.periodYear());
        bill.setPreviousElectricityIndex(previousIndex);
        bill.setCurrentElectricityIndex(currentIndex);
        bill.setElectricityUnitPrice(request.electricityUnitPrice());
        bill.setWaterUnitPrice(request.waterUnitPrice());
        bill.setTenantCount(tenantCount);
        bill.setElectricityAmount(electricityAmount);
        bill.setWaterAmount(waterAmount);
        bill.setTotalAmount(electricityAmount.add(waterAmount));
        return bill;
    }
}
