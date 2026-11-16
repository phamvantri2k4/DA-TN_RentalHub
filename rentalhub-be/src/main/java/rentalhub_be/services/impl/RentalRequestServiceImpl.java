package rentalhub_be.services.impl;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rentalhub_be.common.constant.RentalContractStatus;
import rentalhub_be.common.constant.RentalRequestStatus;
import rentalhub_be.common.constant.RentalRequestType;
import rentalhub_be.common.constant.RoomStatus;
import rentalhub_be.common.constant.RoomTenantAssignmentStatus;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.common.util.ContractTemplateRenderer;
import rentalhub_be.common.util.PageRequestUtils;
import rentalhub_be.dto.rentalrequests.CreateRentalRequest;
import rentalhub_be.dto.rentalrequests.RentalRequestPendingSummary;
import rentalhub_be.dto.rentalrequests.RentalRequestResponse;
import rentalhub_be.dto.rentalrequests.RentalRequestTypeSummary;
import rentalhub_be.dto.rentalrequests.UpdateRentalRequestStatusRequest;
import rentalhub_be.dto.rooms.UpdateRoomStatusRequest;
import rentalhub_be.entities.RentalContract;
import rentalhub_be.entities.RentalRequest;
import rentalhub_be.entities.Room;
import rentalhub_be.entities.RoomTenantAssignment;
import rentalhub_be.entities.User;
import rentalhub_be.mapper.RentalRequestMapper;
import rentalhub_be.repository.RentalContractRepository;
import rentalhub_be.repository.RentalRequestRepository;
import rentalhub_be.repository.RoomTenantAssignmentRepository;
import rentalhub_be.repository.UserRepository;
import rentalhub_be.services.NotificationService;
import rentalhub_be.services.RentalRequestService;
import rentalhub_be.services.RoomService;

@Service
public class RentalRequestServiceImpl implements RentalRequestService {

    private static final int DEFAULT_PAGE_SIZE = 9;
    private static final String NOTIFICATION_TYPE_RENTAL_REQUEST_CREATED = "RENTAL_REQUEST_CREATED";
    private static final String NOTIFICATION_TYPE_MOVE_OUT_REQUESTED = "MOVE_OUT_REQUESTED";
    private static final String NOTIFICATION_TYPE_MOVE_OUT_ACCEPTED = "MOVE_OUT_ACCEPTED";
    private static final String NOTIFICATION_TYPE_MOVE_OUT_REJECTED = "MOVE_OUT_REJECTED";
    private static final String RELATED_TYPE_RENTAL_REQUEST = "RENTAL_REQUEST";
    private static final Sort SENT_AT_SORT = Sort.by(Sort.Direction.DESC, "sentAt")
            .and(Sort.by(Sort.Direction.DESC, "id"));
    private static final List<String> PENDING_REQUEST_STATUSES =
            List.of(RentalRequestStatus.PENDING);
    private static final List<String> ACCEPTED_REQUEST_STATUSES =
            List.of(RentalRequestStatus.ACCEPTED);
    private static final List<String> CURRENT_CONTRACT_STATUSES = List.of(
            RentalContractStatus.ACTIVE,
            RentalContractStatus.PENDING_SIGNATURE,
            RentalContractStatus.DRAFT);

    private final RentalRequestRepository rentalRequestRepository;
    private final UserRepository userRepository;
    private final RoomService roomService;
    private final RentalRequestMapper rentalRequestMapper;
    private final RentalContractRepository rentalContractRepository;
    private final RoomTenantAssignmentRepository roomTenantAssignmentRepository;
    private final NotificationService notificationService;

    public RentalRequestServiceImpl(RentalRequestRepository rentalRequestRepository,
            UserRepository userRepository, RoomService roomService,
            RentalRequestMapper rentalRequestMapper,
            RentalContractRepository rentalContractRepository,
            RoomTenantAssignmentRepository roomTenantAssignmentRepository,
            NotificationService notificationService) {
        this.rentalRequestRepository = rentalRequestRepository;
        this.userRepository = userRepository;
        this.roomService = roomService;
        this.rentalRequestMapper = rentalRequestMapper;
        this.rentalContractRepository = rentalContractRepository;
        this.roomTenantAssignmentRepository = roomTenantAssignmentRepository;
        this.notificationService = notificationService;
    }

    @Override
    @Transactional
    public RentalRequestResponse createRentalRequest(Long renterId, CreateRentalRequest request) {
        // Yêu cầu trả phòng: luồng riêng — cần hợp đồng ACTIVE trên phòng, không dùng phòng public.
        if (RentalRequestType.MOVE_OUT.equals(request.requestType())) {
            return createMoveOutRequest(renterId, request);
        }

        if (hasBlockingRequest(renterId, request)) {
            throw new AppException(ErrorCode.RENTAL_REQUEST_ALREADY_EXISTS,
                    "Bạn đã có yêu cầu đang được xử lý cho phòng này.",
                    HttpStatus.CONFLICT);
        }

        User renter = userRepository.findById(renterId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND,
                        "Không tìm thấy người dùng.", HttpStatus.NOT_FOUND));
        Room room = roomService.getPublicRoom(request.roomId());

        RentalRequest rentalRequest = new RentalRequest();
        rentalRequest.setRenter(renter);
        rentalRequest.setRoom(room);
        rentalRequest.setRequestType(request.requestType());
        rentalRequest.setStatus(RentalRequestStatus.PENDING);
        rentalRequest.setNote(request.note());

        RentalRequest saved = rentalRequestRepository.saveAndFlush(rentalRequest);

        // Báo cho chủ trọ biết có yêu cầu mới cần xem.
        boolean viewing = RentalRequestType.VIEWING.equals(saved.getRequestType());
        notificationService.notify(
                room.getHostel().getOwner().getId(),
                NOTIFICATION_TYPE_RENTAL_REQUEST_CREATED,
                renter.getFullName()
                        + (viewing ? " muốn xem phòng " : " gửi yêu cầu thuê ")
                        + room.getName() + " (" + room.getHostel().getName() + ").",
                RELATED_TYPE_RENTAL_REQUEST,
                saved.getId());

        return rentalRequestMapper.toResponse(saved);
    }

    /**
     * Người thuê gửi yêu cầu trả phòng: phải đang là người thuê chính của phòng
     * qua hợp đồng ACTIVE, và chưa có yêu cầu trả phòng nào đang chờ xử lý.
     */
    private RentalRequestResponse createMoveOutRequest(Long renterId, CreateRentalRequest request) {
        if (rentalRequestRepository.existsByRenter_IdAndRoom_IdAndRequestTypeAndStatusIn(
                renterId, request.roomId(), RentalRequestType.MOVE_OUT,
                PENDING_REQUEST_STATUSES)) {
            throw new AppException(ErrorCode.RENTAL_REQUEST_ALREADY_EXISTS,
                    "Bạn đã có yêu cầu trả phòng đang chờ xử lý.",
                    HttpStatus.CONFLICT);
        }

        User renter = userRepository.findById(renterId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND,
                        "Không tìm thấy người dùng.", HttpStatus.NOT_FOUND));

        RentalContract activeContract = rentalContractRepository
                .findByRenter_IdAndRoom_IdAndStatus(renterId, request.roomId(),
                        RentalContractStatus.ACTIVE)
                .orElseThrow(() -> new AppException(ErrorCode.RENTAL_REQUEST_ROOM_NOT_AVAILABLE,
                        "Bạn chỉ có thể yêu cầu trả phòng đang thuê với hợp đồng còn hiệu lực.",
                        HttpStatus.BAD_REQUEST));

        Room room = activeContract.getRoom();

        RentalRequest rentalRequest = new RentalRequest();
        rentalRequest.setRenter(renter);
        rentalRequest.setRoom(room);
        rentalRequest.setRequestType(RentalRequestType.MOVE_OUT);
        rentalRequest.setStatus(RentalRequestStatus.PENDING);
        rentalRequest.setNote(request.note());

        RentalRequest saved = rentalRequestRepository.saveAndFlush(rentalRequest);

        // Báo cho chủ trọ biết có yêu cầu trả trọ cần duyệt.
        notificationService.notify(
                room.getHostel().getOwner().getId(),
                NOTIFICATION_TYPE_MOVE_OUT_REQUESTED,
                renter.getFullName() + " yêu cầu trả trọ " + room.getName()
                        + " (" + room.getHostel().getName() + ").",
                RELATED_TYPE_RENTAL_REQUEST,
                saved.getId());

        return rentalRequestMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<RentalRequestResponse> getRentalRequests(
            Long userId, String role, String status, String requestType, Long roomId,
            Pageable pageable) {
        Pageable pageRequest = PageRequestUtils.sanitize(pageable, DEFAULT_PAGE_SIZE, SENT_AT_SORT);
        String normalizedStatus = normalizeStatus(status);
        String normalizedType = normalizeType(requestType);

        // Phạm vi xem: chủ trọ thấy yêu cầu trên các phòng của mình, người thuê
        // chỉ thấy yêu cầu do chính mình gửi. Lọc phòng/trạng thái/loại là tuỳ chọn.
        boolean owner = "OWNER".equals(role);
        Page<RentalRequest> requests = rentalRequestRepository.search(
                owner ? userId : null,
                owner ? null : userId,
                roomId,
                normalizedStatus,
                normalizedType,
                pageRequest);

        return PageResponse.of(requests.map(rentalRequestMapper::toResponse));
    }

    @Override
    @Transactional(readOnly = true)
    public RentalRequestTypeSummary getTypeSummary(
            Long userId, String role, String status, Long roomId) {
        String normalizedStatus = normalizeStatus(status);
        boolean owner = "OWNER".equals(role);
        Long ownerId = owner ? userId : null;
        Long renterId = owner ? null : userId;

        long total = rentalRequestRepository.countSearch(
                ownerId, renterId, roomId, normalizedStatus, null);
        long rent = rentalRequestRepository.countSearch(
                ownerId, renterId, roomId, normalizedStatus, RentalRequestType.RENT);
        long viewing = rentalRequestRepository.countSearch(
                ownerId, renterId, roomId, normalizedStatus, RentalRequestType.VIEWING);
        long moveOut = rentalRequestRepository.countSearch(
                ownerId, renterId, roomId, normalizedStatus, RentalRequestType.MOVE_OUT);

        return new RentalRequestTypeSummary(total, rent, viewing, moveOut);
    }

    private String normalizeStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }

        String normalized = status.trim().toUpperCase(Locale.ROOT);
        if (!RentalRequestStatus.ALL.contains(normalized)) {
            throw new AppException(ErrorCode.VALIDATION_FAILED,
                    "Trạng thái yêu cầu không hợp lệ.", HttpStatus.BAD_REQUEST);
        }
        return normalized;
    }

    private String normalizeType(String requestType) {
        if (requestType == null || requestType.isBlank()) {
            return null;
        }

        String normalized = requestType.trim().toUpperCase(Locale.ROOT);
        if (!RentalRequestType.ALL.contains(normalized)) {
            throw new AppException(ErrorCode.VALIDATION_FAILED,
                    "Loại yêu cầu không hợp lệ.", HttpStatus.BAD_REQUEST);
        }
        return normalized;
    }

    @Override
    @Transactional
    public RentalRequestResponse updateRentalRequestStatus(
            Long ownerId, Long requestId, UpdateRentalRequestStatusRequest request) {
        RentalRequest rentalRequest = rentalRequestRepository.findById(requestId)
                .orElseThrow(() -> new AppException(ErrorCode.RENTAL_REQUEST_NOT_FOUND,
                        "Không tìm thấy yêu cầu thuê.", HttpStatus.NOT_FOUND));

        Room room = roomService.getOwnedRoom(ownerId, rentalRequest.getRoom().getId(),
                "Bạn không có quyền xử lý yêu cầu thuê này.");

        String status = request.status();
        if (!RentalRequestStatus.ACCEPTED.equals(status)
                && !RentalRequestStatus.REJECTED.equals(status)) {
            throw new AppException(ErrorCode.VALIDATION_FAILED,
                    "Trạng thái chỉ nhận giá trị ACCEPTED hoặc REJECTED",
                    HttpStatus.BAD_REQUEST);
        }

        if (status.equals(rentalRequest.getStatus())) {
            return rentalRequestMapper.toResponse(rentalRequest);
        }

        if (!RentalRequestStatus.PENDING.equals(rentalRequest.getStatus())) {
            throw new AppException(ErrorCode.RENTAL_REQUEST_STATUS_UPDATE_CONFLICT,
                    "Chỉ có thể xử lý yêu cầu đang chờ xử lý.",
                    HttpStatus.CONFLICT);
        }

        if (RentalRequestStatus.ACCEPTED.equals(status)
                && RentalRequestType.RENT.equals(rentalRequest.getRequestType())) {
            if (!RoomStatus.AVAILABLE.equals(room.getStatus())) {
                throw new AppException(ErrorCode.RENTAL_REQUEST_ROOM_NOT_AVAILABLE,
                        "Phòng không còn trống nên không thể xác nhận thuê.",
                        HttpStatus.CONFLICT);
            }

            roomService.updateRoomStatus(ownerId, room.getId(),
                    new UpdateRoomStatusRequest(RoomStatus.RENTED));
            rejectCompetingRequests(room.getId(), rentalRequest.getId());
        }

        rentalRequest.setStatus(status);
        rentalRequest.setUpdatedAt(LocalDateTime.now());
        RentalRequestResponse response = rentalRequestMapper.toResponse(
                rentalRequestRepository.saveAndFlush(rentalRequest));

        if (RentalRequestStatus.ACCEPTED.equals(status)
                && RentalRequestType.RENT.equals(rentalRequest.getRequestType())) {
            // Ghi trạng thái ACCEPTED xuống DB trước để trigger kích hoạt hợp đồng
            // kiểm tra được điều kiện "yêu cầu đã chấp nhận".
            createActiveContractForRequest(rentalRequest, room);
        }

        // Duyệt yêu cầu trả phòng: kết thúc hợp đồng ACTIVE (TERMINATED + EndedAt),
        // trả phòng về AVAILABLE và kết thúc các người ở chung liên quan.
        if (RentalRequestStatus.ACCEPTED.equals(status)
                && RentalRequestType.MOVE_OUT.equals(rentalRequest.getRequestType())) {
            completeMoveOutRequest(ownerId, rentalRequest);
        }

        // Báo kết quả duyệt trả trọ cho người thuê.
        if (RentalRequestType.MOVE_OUT.equals(rentalRequest.getRequestType())) {
            boolean accepted = RentalRequestStatus.ACCEPTED.equals(status);
            notificationService.notify(
                    rentalRequest.getRenter().getId(),
                    accepted ? NOTIFICATION_TYPE_MOVE_OUT_ACCEPTED
                            : NOTIFICATION_TYPE_MOVE_OUT_REJECTED,
                    accepted
                            ? "Chủ trọ đã duyệt yêu cầu trả trọ " + room.getName()
                                    + ". Tin đăng phòng đã được mở lại."
                            : "Chủ trọ đã từ chối yêu cầu trả trọ " + room.getName() + ".",
                    RELATED_TYPE_RENTAL_REQUEST,
                    rentalRequest.getId());
        }

        return response;
    }

    /**
     * Chủ trọ duyệt yêu cầu trả phòng: chấm dứt hợp đồng ACTIVE của người thuê
     * trên phòng (TERMINATED + EndedAt = thời điểm duyệt), trả phòng về AVAILABLE
     * (phát hành lại tin đăng) và kết thúc các người ở chung còn ACTIVE.
     */
    private void completeMoveOutRequest(Long ownerId, RentalRequest rentalRequest) {
        Room room = rentalRequest.getRoom();

        RentalContract activeContract = rentalContractRepository
                .findByRoom_IdAndStatus(room.getId(), RentalContractStatus.ACTIVE)
                .orElseThrow(() -> new AppException(ErrorCode.RENTAL_CONTRACT_NOT_FOUND,
                        "Phòng không còn hợp đồng đang hiệu lực.", HttpStatus.CONFLICT));

        if (!rentalRequest.getRenter().getId().equals(activeContract.getRenter().getId())) {
            throw new AppException(ErrorCode.REVIEW_FORBIDDEN,
                    "Yêu cầu trả phòng không thuộc hợp đồng đang hiệu lực của phòng này.",
                    HttpStatus.FORBIDDEN);
        }

        LocalDateTime moveOutDate = LocalDateTime.now();
        activeContract.setStatus(RentalContractStatus.TERMINATED);
        activeContract.setEndedAt(moveOutDate);
        activeContract.setUpdatedAt(moveOutDate);
        rentalContractRepository.saveAndFlush(activeContract);

        // Trả phòng: phòng về AVAILABLE và phát hành lại tin đăng (như luồng huỷ hợp đồng).
        roomService.releaseRoomAfterContractCancelled(room.getId());

        // Kết thúc người ở chung (nhập tay) còn ACTIVE trong kỳ trả phòng.
        roomTenantAssignmentRepository
                .findByRoom_IdAndStatusOrderByCreatedAtAscIdAsc(room.getId(),
                        RoomTenantAssignmentStatus.ACTIVE)
                .forEach(assignment -> {
                    assignment.setStatus(RoomTenantAssignmentStatus.ENDED);
                    assignment.setEndedAt(moveOutDate);
                    roomTenantAssignmentRepository.save(assignment);
                });
    }

    @Override
    @Transactional
    public RentalRequestResponse confirmRental(Long ownerId, Long requestId) {
        RentalRequest rentalRequest = rentalRequestRepository.findById(requestId)
                .orElseThrow(() -> new AppException(ErrorCode.RENTAL_REQUEST_NOT_FOUND,
                        "Không tìm thấy yêu cầu thuê.", HttpStatus.NOT_FOUND));

        Room room = roomService.getOwnedRoom(ownerId, rentalRequest.getRoom().getId(),
                "Bạn không có quyền xử lý yêu cầu thuê này.");

        if (!RentalRequestType.VIEWING.equals(rentalRequest.getRequestType())) {
            throw new AppException(ErrorCode.VALIDATION_FAILED,
                    "Chỉ xác nhận thuê cho yêu cầu xem phòng.",
                    HttpStatus.BAD_REQUEST);
        }

        if (!RentalRequestStatus.ACCEPTED.equals(rentalRequest.getStatus())) {
            throw new AppException(ErrorCode.RENTAL_REQUEST_STATUS_UPDATE_CONFLICT,
                    "Chỉ có thể xác nhận thuê cho yêu cầu đã được chấp nhận.",
                    HttpStatus.CONFLICT);
        }

        if (RoomStatus.RENTED.equals(room.getStatus())) {
            return rentalRequestMapper.toResponse(rentalRequest);
        }

        if (!RoomStatus.AVAILABLE.equals(room.getStatus())) {
            throw new AppException(ErrorCode.RENTAL_REQUEST_ROOM_NOT_AVAILABLE,
                    "Phòng không còn trống nên không thể xác nhận thuê.",
                    HttpStatus.CONFLICT);
        }

        roomService.updateRoomStatus(ownerId, room.getId(),
                new UpdateRoomStatusRequest(RoomStatus.RENTED));
        rejectCompetingRequests(room.getId(), rentalRequest.getId());

        rentalRequest.setUpdatedAt(LocalDateTime.now());
        RentalRequestResponse response = rentalRequestMapper.toResponse(
                rentalRequestRepository.saveAndFlush(rentalRequest));

        // Ghi trạng thái ACCEPTED xuống DB trước để trigger kích hoạt hợp đồng
        // kiểm tra được điều kiện "yêu cầu đã chấp nhận".
        createActiveContractForRequest(rentalRequest, room);

        return response;
    }

    @Override
    @Transactional
    public RentalRequestResponse cancelRentalRequest(Long renterId, Long requestId) {
        RentalRequest rentalRequest = rentalRequestRepository.findById(requestId)
                .orElseThrow(() -> new AppException(ErrorCode.RENTAL_REQUEST_NOT_FOUND,
                        "Không tìm thấy yêu cầu thuê.", HttpStatus.NOT_FOUND));

        if (!rentalRequest.getRenter().getId().equals(renterId)) {
            throw new AppException(ErrorCode.AUTH_FORBIDDEN,
                    "Bạn không có quyền huỷ yêu cầu thuê này.", HttpStatus.FORBIDDEN);
        }

        if (!RentalRequestStatus.PENDING.equals(rentalRequest.getStatus())) {
            throw new AppException(ErrorCode.RENTAL_REQUEST_STATUS_UPDATE_CONFLICT,
                    "Chỉ có thể huỷ yêu cầu đang chờ xử lý.", HttpStatus.CONFLICT);
        }

        rentalRequest.setStatus(RentalRequestStatus.CANCELLED);
        rentalRequest.setUpdatedAt(LocalDateTime.now());

        return rentalRequestMapper.toResponse(rentalRequestRepository.saveAndFlush(rentalRequest));
    }

    @Override
    @Transactional(readOnly = true)
    public long countUnread(Long userId, String role) {
        if ("OWNER".equals(role)) {
            return rentalRequestRepository.countByRoom_Hostel_Owner_IdAndStatus(
                    userId, RentalRequestStatus.PENDING);
        }
        if ("RENTER".equals(role)) {
            return rentalRequestRepository.countByRenter_IdAndStatus(
                    userId, RentalRequestStatus.PENDING);
        }
        return 0;
    }

    @Override
    @Transactional(readOnly = true)
    public RentalRequestPendingSummary getPendingSummary(Long userId, String role) {
        if ("OWNER".equals(role)) {
            return new RentalRequestPendingSummary(
                    rentalRequestRepository.countByRoom_Hostel_Owner_IdAndStatus(
                            userId, RentalRequestStatus.PENDING),
                    rentalRequestRepository
                            .countByRoom_Hostel_Owner_IdAndStatusAndRequestType(
                                    userId, RentalRequestStatus.PENDING,
                                    RentalRequestType.MOVE_OUT));
        }
        if ("RENTER".equals(role)) {
            return new RentalRequestPendingSummary(
                    rentalRequestRepository.countByRenter_IdAndStatus(
                            userId, RentalRequestStatus.PENDING),
                    rentalRequestRepository.countByRenter_IdAndStatusAndRequestType(
                            userId, RentalRequestStatus.PENDING,
                            RentalRequestType.MOVE_OUT));
        }
        return new RentalRequestPendingSummary(0, 0);
    }

    @Override
    @Transactional
    public void markAllRead(Long userId, String role) {
        if (!"OWNER".equals(role)) {
            return;
        }
        rentalRequestRepository.markAllReadByOwnerId(userId);
    }

    private void rejectCompetingRequests(Long roomId, Long requestId) {
        List<RentalRequest> competingRequests = rentalRequestRepository
                .findByRoom_IdAndStatusAndIdNot(roomId, RentalRequestStatus.PENDING, requestId);
        if (competingRequests.isEmpty()) {
            return;
        }

        LocalDateTime updatedAt = LocalDateTime.now();
        competingRequests.forEach(competingRequest -> {
            competingRequest.setStatus(RentalRequestStatus.REJECTED);
            competingRequest.setUpdatedAt(updatedAt);
        });
        rentalRequestRepository.saveAll(competingRequests);
    }

    /**
     * Tự động tạo hợp đồng từ mẫu chuẩn khi một giao dịch thuê được xác nhận,
     * và kích hoạt ngay (ACTIVE) — theo nghiệp vụ: hợp đồng thực tế ký giấy bên
     * ngoài, hệ thống chỉ lưu trữ nên không có bước ký/kích hoạt thủ công.
     * Cách thức: ghi DRAFT trước rồi cập nhật sang ACTIVE để trigger
     * {@code TR_RentalContracts_RequireAcceptedRequest_Update} kiểm tra đúng
     * điều kiện (yêu cầu RENT đã ACCEPTED). Lỗi tạo hợp đồng không làm hỏng
     * việc xác nhận thuê.
     */
    private void createActiveContractForRequest(RentalRequest rentalRequest, Room room) {
        if (rentalContractRepository.existsCurrentByRentalRequest_Id(rentalRequest.getId())) {
            return;
        }

        LocalDateTime startDate = LocalDateTime.now();
        RentalContract contract = new RentalContract();
        contract.setRentalRequest(rentalRequest);
        contract.setRoom(room);
        contract.setOwner(room.getHostel().getOwner());
        contract.setRenter(rentalRequest.getRenter());
        contract.setStartDate(startDate);
        contract.setMonthlyPrice(room.getPrice());
        contract.setDeposit(room.getDeposit());
        contract.setTerms(ContractTemplateRenderer.renderDefaultTerms(
                rentalRequest, startDate, null, room.getPrice(), room.getDeposit(), null));
        contract.setStatus(RentalContractStatus.DRAFT);
        rentalContractRepository.saveAndFlush(contract);

        // Kích hoạt ngay: hợp đồng hiệu lực ngay khi chấp nhận thuê.
        contract.setStatus(RentalContractStatus.ACTIVE);
        contract.setUpdatedAt(LocalDateTime.now());
        rentalContractRepository.saveAndFlush(contract);
    }

    /**
     * Chỉ chặn yêu cầu trùng khi yêu cầu cũ còn hiệu lực thực sự:
     * đang chờ xử lý, là lịch xem đã chấp nhận, hoặc đang có hợp đồng hiện tại.
     * Yêu cầu thuê cũ đã gắn với hợp đồng huỷ/hoàn tất không được chặn đăng ký lại.
     */
    private boolean hasBlockingRequest(Long renterId, CreateRentalRequest request) {
        if (rentalRequestRepository.existsByRenter_IdAndRoom_IdAndRequestTypeAndStatusIn(
                renterId, request.roomId(), request.requestType(),
                PENDING_REQUEST_STATUSES)) {
            return true;
        }

        if (RentalRequestType.VIEWING.equals(request.requestType())
                && rentalRequestRepository.existsByRenter_IdAndRoom_IdAndRequestTypeAndStatusIn(
                        renterId, request.roomId(), request.requestType(),
                        ACCEPTED_REQUEST_STATUSES)) {
            return true;
        }

        return rentalContractRepository.existsByRenter_IdAndRoom_IdAndStatusIn(
                renterId, request.roomId(), CURRENT_CONTRACT_STATUSES);
    }
}
