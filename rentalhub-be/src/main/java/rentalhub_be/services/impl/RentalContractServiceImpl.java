package rentalhub_be.services.impl;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Locale;
import java.util.Set;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rentalhub_be.common.constant.RentalContractStatus;
import rentalhub_be.common.constant.RentalRequestStatus;
import rentalhub_be.common.constant.RentalRequestType;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.common.util.ContractTemplateRenderer;
import rentalhub_be.common.util.PageRequestUtils;
import rentalhub_be.dto.contracts.CreateContractRequest;
import rentalhub_be.dto.contracts.RentalContractResponse;
import rentalhub_be.dto.contracts.UpdateContractRequest;
import rentalhub_be.dto.contracts.UpdateContractStatusRequest;
import rentalhub_be.entities.RentalContract;
import rentalhub_be.entities.RentalRequest;
import rentalhub_be.entities.Room;
import rentalhub_be.entities.User;
import rentalhub_be.mapper.RentalContractMapper;
import rentalhub_be.repository.RentalContractRepository;
import rentalhub_be.repository.RentalRequestRepository;
import rentalhub_be.services.RentalContractService;
import rentalhub_be.services.RoomService;

@Service
public class RentalContractServiceImpl implements RentalContractService {

    private final RentalContractRepository rentalContractRepository;
    private final RentalRequestRepository rentalRequestRepository;
    private final RoomService roomService;
    private final RentalContractMapper rentalContractMapper;

    public RentalContractServiceImpl(RentalContractRepository rentalContractRepository,
            RentalRequestRepository rentalRequestRepository, RoomService roomService,
            RentalContractMapper rentalContractMapper) {
        this.rentalContractRepository = rentalContractRepository;
        this.rentalRequestRepository = rentalRequestRepository;
        this.roomService = roomService;
        this.rentalContractMapper = rentalContractMapper;
    }

    @Override
    @Transactional
    public RentalContractResponse createContract(Long ownerId, CreateContractRequest request) {
        RentalRequest rentalRequest = rentalRequestRepository.findById(request.rentalRequestId())
                .orElseThrow(() -> new AppException(ErrorCode.RENTAL_REQUEST_NOT_FOUND,
                        "Không tìm thấy yêu cầu thuê.", HttpStatus.NOT_FOUND));

        if (!RentalRequestStatus.ACCEPTED.equals(rentalRequest.getStatus())) {
            throw new AppException(ErrorCode.RENTAL_CONTRACT_CREATE_CONFLICT,
                    "Chỉ có thể tạo hợp đồng cho yêu cầu thuê đã được chấp nhận.",
                    HttpStatus.CONFLICT);
        }

        Room room = roomService.getOwnedRoom(ownerId, rentalRequest.getRoom().getId(),
                "Bạn không có quyền tạo hợp đồng cho phòng này.");

        if (rentalContractRepository.existsCurrentByRentalRequest_Id(request.rentalRequestId())) {
            throw new AppException(ErrorCode.RENTAL_CONTRACT_ALREADY_EXISTS,
                    "Yêu cầu thuê này đã có hợp đồng đang hiện hành.", HttpStatus.CONFLICT);
        }

        if (request.endDate() != null && request.endDate().isBefore(request.startDate())) {
            throw new AppException(ErrorCode.VALIDATION_FAILED,
                    "Ngày kết thúc phải sau ngày bắt đầu.", HttpStatus.BAD_REQUEST);
        }

        RentalContract contract = new RentalContract();
        contract.setRentalRequest(rentalRequest);
        contract.setRoom(room);
        contract.setOwner(room.getHostel().getOwner());
        contract.setRenter(rentalRequest.getRenter());
        contract.setStartDate(request.startDate());
        contract.setEndDate(request.endDate());
        contract.setMonthlyPrice(request.monthlyPrice());
        contract.setDeposit(request.deposit());
        contract.setPaymentDueDay(request.paymentDueDay());
        // Điều khoản trống -> dùng mẫu hợp đồng chuẩn, ánh xạ thông tin từ yêu cầu thuê.
        contract.setTerms(request.terms() != null && !request.terms().isBlank()
                ? request.terms()
                : ContractTemplateRenderer.renderDefaultTerms(
                        rentalRequest, request.startDate(), request.endDate(),
                        request.monthlyPrice(), request.deposit(), request.paymentDueDay()));
        contract.setStatus(RentalContractStatus.DRAFT);

        try {
            return rentalContractMapper.toResponse(
                    rentalContractRepository.saveAndFlush(contract));
        } catch (DataIntegrityViolationException e) {
            throw new AppException(ErrorCode.RENTAL_CONTRACT_ALREADY_EXISTS,
                    "Yêu cầu thuê này đã có hợp đồng.", HttpStatus.CONFLICT);
        }
    }

    /**
     * Trả về hợp đồng của yêu cầu thuê; chưa có (hoặc bản cũ đã kết thúc) thì
     * tự sinh từ mẫu chuẩn theo thông tin của yêu cầu và kích hoạt ngay —
     * theo nghiệp vụ: hợp đồng thực tế ký giấy bên ngoài, hệ thống chỉ lưu trữ,
     * không có bước ký/kích hoạt thủ công.
     * Cả owner và renter của giao dịch đều được xem.
     */
    @Override
    @Transactional
    public RentalContractResponse getOrCreateByRentalRequest(
            Long userId, String role, Long requestId) {
        RentalRequest rentalRequest = rentalRequestRepository.findById(requestId)
                .orElseThrow(() -> new AppException(ErrorCode.RENTAL_REQUEST_NOT_FOUND,
                        "Không tìm thấy yêu cầu thuê.", HttpStatus.NOT_FOUND));

        Room room = rentalRequest.getRoom();
        if ("OWNER".equals(role)) {
            roomService.getOwnedRoom(userId, room.getId(),
                    "Bạn không có quyền xem hợp đồng này.");
        } else if (!rentalRequest.getRenter().getId().equals(userId)) {
            throw new AppException(ErrorCode.AUTH_FORBIDDEN,
                    "Bạn không có quyền xem hợp đồng này.", HttpStatus.FORBIDDEN);
        }

        RentalContract contract = rentalContractRepository
                .findByRentalRequest_Id(requestId)
                .filter(c -> isCurrentStatus(c.getStatus()))
                .orElseGet(() -> {
                    if (!RentalRequestStatus.ACCEPTED.equals(rentalRequest.getStatus())) {
                        throw new AppException(ErrorCode.RENTAL_CONTRACT_CREATE_CONFLICT,
                                "Chỉ yêu cầu thuê đã được chấp nhận mới có hợp đồng.",
                                HttpStatus.CONFLICT);
                    }

                    LocalDateTime startDate = LocalDateTime.now();
                    RentalContract created = new RentalContract();
                    created.setRentalRequest(rentalRequest);
                    created.setRoom(room);
                    created.setOwner(room.getHostel().getOwner());
                    created.setRenter(rentalRequest.getRenter());
                    created.setStartDate(startDate);
                    created.setMonthlyPrice(room.getPrice());
                    created.setDeposit(room.getDeposit());
                    created.setTerms(ContractTemplateRenderer.renderDefaultTerms(
                            rentalRequest, startDate, null, room.getPrice(),
                            room.getDeposit(), null));
                    created.setStatus(RentalContractStatus.DRAFT);
                    rentalContractRepository.saveAndFlush(created);

                    // Kích hoạt ngay: hợp đồng hiệu lực ngay khi được tạo lại từ
                    // yêu cầu đã chấp nhận (không có bước ký/kích hoạt thủ công).
                    created.setStatus(RentalContractStatus.ACTIVE);
                    created.setUpdatedAt(LocalDateTime.now());
                    return rentalContractRepository.saveAndFlush(created);
                });

        return rentalContractMapper.toResponse(contract);
    }

    /**
     * Owner cập nhật hợp đồng nháp: ngày, giá, cọc, ngày thanh toán và điều khoản.
     * Chỉ hợp đồng DRAFT được sửa; điều khoản bỏ trống sẽ render lại từ mẫu chuẩn
     * theo dữ liệu mới để tài liệu luôn khớp với thông tin hiện hành.
     */
    @Override
    @Transactional
    public RentalContractResponse updateContract(
            Long ownerId, Long contractId, UpdateContractRequest request) {
        RentalContract contract = rentalContractRepository.findById(contractId)
                .orElseThrow(() -> new AppException(ErrorCode.RENTAL_CONTRACT_NOT_FOUND,
                        "Không tìm thấy hợp đồng.", HttpStatus.NOT_FOUND));

        if (!contract.getOwner().getId().equals(ownerId)) {
            throw new AppException(ErrorCode.AUTH_FORBIDDEN,
                    "Bạn không có quyền chỉnh sửa hợp đồng này.", HttpStatus.FORBIDDEN);
        }
        if (!RentalContractStatus.DRAFT.equals(contract.getStatus())) {
            throw new AppException(ErrorCode.RENTAL_CONTRACT_UPDATE_CONFLICT,
                    "Chỉ hợp đồng ở trạng thái nháp mới có thể chỉnh sửa.",
                    HttpStatus.CONFLICT);
        }

        LocalDateTime startDate = request.startDate() != null
                ? request.startDate()
                : contract.getStartDate();
        LocalDateTime endDate = request.endDate() != null
                ? request.endDate()
                : contract.getEndDate();
        if (endDate != null && endDate.isBefore(startDate)) {
            throw new AppException(ErrorCode.VALIDATION_FAILED,
                    "Ngày kết thúc phải sau ngày bắt đầu.", HttpStatus.BAD_REQUEST);
        }

        if (request.startDate() != null) {
            contract.setStartDate(startDate);
        }
        if (request.endDate() != null) {
            contract.setEndDate(endDate);
        }
        if (request.monthlyPrice() != null) {
            contract.setMonthlyPrice(request.monthlyPrice());
        }
        if (request.deposit() != null) {
            contract.setDeposit(request.deposit());
        }
        if (request.paymentDueDay() != null) {
            contract.setPaymentDueDay(request.paymentDueDay());
        }

        if (request.terms() != null) {
            // Điều khoản trống -> render lại từ mẫu chuẩn với dữ liệu vừa cập nhật.
            contract.setTerms(request.terms().isBlank()
                    ? ContractTemplateRenderer.renderDefaultTerms(
                            contract.getRentalRequest(), contract.getStartDate(),
                            contract.getEndDate(), contract.getMonthlyPrice(),
                            contract.getDeposit(), contract.getPaymentDueDay())
                    : request.terms());
        }

        contract.setUpdatedAt(LocalDateTime.now());
        return rentalContractMapper.toResponse(
                rentalContractRepository.saveAndFlush(contract));
    }

    /**
     * Owner đổi trạng thái hợp đồng, ánh xạ đúng các transition mà trigger
     * {@code TR_RentalContracts_RequireAcceptedRequest_Update} cho phép:
     * DRAFT -> PENDING_SIGNATURE/ACTIVE/CANCELLED, PENDING_SIGNATURE -> ACTIVE/CANCELLED,
     * ACTIVE -> COMPLETED/TERMINATED; các trạng thái kết thúc bị đóng băng.
     * Hợp đồng trên hệ thống chỉ lưu trữ/tham khảo (ký giấy ngoài), nên kích hoạt
     * chỉ yêu cầu: yêu cầu thuê RENT đã ACCEPTED + đúng chủ trọ + không trùng hợp
     * đồng ACTIVE khác của phòng. Khi kích hoạt ACTIVE, trigger DB tự đồng bộ
     * trạng thái phòng/bài đăng — Java không lặp lại logic đó.
     */
    @Override
    @Transactional
    public RentalContractResponse updateContractStatus(
            Long ownerId, Long contractId, UpdateContractStatusRequest request) {
        RentalContract contract = rentalContractRepository.findById(contractId)
                .orElseThrow(() -> new AppException(ErrorCode.RENTAL_CONTRACT_NOT_FOUND,
                        "Không tìm thấy hợp đồng.", HttpStatus.NOT_FOUND));

        if (!contract.getOwner().getId().equals(ownerId)) {
            throw new AppException(ErrorCode.AUTH_FORBIDDEN,
                    "Bạn không có quyền thay đổi trạng thái hợp đồng này.", HttpStatus.FORBIDDEN);
        }

        String currentStatus = contract.getStatus();
        String nextStatus = request.status();
        if (!isAllowedTransition(currentStatus, nextStatus)) {
            throw new AppException(ErrorCode.RENTAL_CONTRACT_STATUS_UPDATE_CONFLICT,
                    "Không thể chuyển hợp đồng từ " + contractStatusLabel(currentStatus)
                            + " sang " + contractStatusLabel(nextStatus) + ".",
                    HttpStatus.CONFLICT);
        }

        if (RentalContractStatus.COMPLETED.equals(nextStatus)
                && contract.getEndDate() == null) {
            // Khớp CHECK CK_RentalContracts_CompletedRequiresEndDate.
            throw new AppException(ErrorCode.RENTAL_CONTRACT_STATUS_UPDATE_CONFLICT,
                    "Hợp đồng cần ngày kết thúc trước khi hoàn tất.",
                    HttpStatus.CONFLICT);
        }

        if (RentalContractStatus.ACTIVE.equals(nextStatus)
                && !RentalContractStatus.ACTIVE.equals(currentStatus)) {
            validateActivation(contract);
        }

        contract.setStatus(nextStatus);
        contract.setUpdatedAt(LocalDateTime.now());

        RentalContract saved;
        try {
            saved = rentalContractRepository.saveAndFlush(contract);
        } catch (DataIntegrityViolationException e) {
            // Trigger DB chặn ACTIVE khi yêu cầu thuê không hợp lệ (không phải RENT
            // đã ACCEPTED, hoặc không đúng chủ trọ của phòng).
            throw new AppException(ErrorCode.RENTAL_CONTRACT_STATUS_UPDATE_CONFLICT,
                    "Chỉ có thể kích hoạt hợp đồng từ yêu cầu thuê đã được chấp nhận.",
                    HttpStatus.CONFLICT);
        }

        // Huỷ hợp đồng trước khi kích hoạt: trả phòng và đăng lại tin. Trigger DB chỉ
        // đồng bộ phòng/bài đăng khi hợp đồng rời trạng thái ACTIVE.
        if (RentalContractStatus.CANCELLED.equals(nextStatus)
                && !RentalContractStatus.ACTIVE.equals(currentStatus)) {
            roomService.releaseRoomAfterContractCancelled(saved.getRoom().getId());
        }

        return rentalContractMapper.toResponse(saved);
    }

    private boolean isAllowedTransition(String currentStatus, String nextStatus) {
        return switch (currentStatus) {
            case RentalContractStatus.DRAFT -> RentalContractStatus.PENDING_SIGNATURE.equals(nextStatus)
                    || RentalContractStatus.ACTIVE.equals(nextStatus)
                    || RentalContractStatus.CANCELLED.equals(nextStatus);
            case RentalContractStatus.PENDING_SIGNATURE -> RentalContractStatus.ACTIVE.equals(nextStatus)
                    || RentalContractStatus.CANCELLED.equals(nextStatus);
            case RentalContractStatus.ACTIVE -> RentalContractStatus.COMPLETED.equals(nextStatus)
                    || RentalContractStatus.TERMINATED.equals(nextStatus);
            // COMPLETED/CANCELLED/TERMINATED là trạng thái kết thúc.
            default -> false;
        };
    }

    /** Hợp đồng "hiện hành": chưa kết thúc, còn chiếm giữ phòng hoặc đang hiệu lực. */
    private static final Set<String> CURRENT_CONTRACT_STATUSES = Set.of(
            RentalContractStatus.DRAFT,
            RentalContractStatus.PENDING_SIGNATURE,
            RentalContractStatus.ACTIVE);

    /** Hợp đồng đã kết thúc — được ghi nhận vào lịch sử thuê phòng. */
    private static final Set<String> ENDED_CONTRACT_STATUSES = Set.of(
            RentalContractStatus.COMPLETED,
            RentalContractStatus.CANCELLED,
            RentalContractStatus.TERMINATED);

    private static final int HISTORY_PAGE_SIZE = 9;

    private static boolean isCurrentStatus(String status) {
        return CURRENT_CONTRACT_STATUSES.contains(status);
    }

    private void validateActivation(RentalContract contract) {
        RentalRequest rentalRequest = contract.getRentalRequest();
        // Hợp đồng hợp lệ khi được tạo từ yêu cầu thuê (RENT) ở trạng thái ACCEPTED.
        boolean acceptedRequest = RentalRequestStatus.ACCEPTED.equals(rentalRequest.getStatus())
                && RentalRequestType.RENT.equals(rentalRequest.getRequestType());
        if (!acceptedRequest) {
            throw new AppException(ErrorCode.RENTAL_CONTRACT_STATUS_UPDATE_CONFLICT,
                    "Chỉ có thể kích hoạt hợp đồng từ yêu cầu thuê đã được chấp nhận.",
                    HttpStatus.CONFLICT);
        }

        Room room = contract.getRoom();
        // Phòng không cần AVAILABLE: trong luồng chuẩn, phòng đã RENTED do chính
        // hợp đồng nháp này giữ từ khi chấp nhận yêu cầu thuê (đồng bộ theo V13).
        // Chỉ chặn khi phòng đang thuộc hợp đồng ACTIVE khác.
        if (rentalContractRepository.findByRoom_IdAndStatus(
                room.getId(), RentalContractStatus.ACTIVE).isPresent()) {
            throw new AppException(ErrorCode.RENTAL_CONTRACT_STATUS_UPDATE_CONFLICT,
                    "Phòng này đã có hợp đồng đang hiệu lực.", HttpStatus.CONFLICT);
        }
    }

    private String contractStatusLabel(String status) {
        return switch (status) {
            case RentalContractStatus.DRAFT -> "nháp";
            case RentalContractStatus.PENDING_SIGNATURE -> "chờ ký";
            case RentalContractStatus.ACTIVE -> "đang hiệu lực";
            case RentalContractStatus.COMPLETED -> "hoàn tất";
            case RentalContractStatus.CANCELLED -> "đã huỷ";
            case RentalContractStatus.TERMINATED -> "đã chấm dứt";
            default -> status;
        };
    }

    /**
     * Lịch sử thuê phòng: chỉ hợp đồng đã kết thúc (COMPLETED/TERMINATED/CANCELLED)
     * được ghi nhận — hợp đồng cũ được giữ nguyên dữ liệu khi phòng cho thuê lại.
     * Owner tra cứu theo nhà trọ của mình, renter tra cứu lần thuê của chính mình.
     * Chỉ đọc, không cho chỉnh sửa dữ liệu hợp đồng đã kết thúc.
     */
    @Override
    @Transactional(readOnly = true)
    public PageResponse<RentalContractResponse> getRentalHistory(
            Long userId, String role, String keyword, Collection<String> statuses,
            LocalDate fromDate, LocalDate toDate, Long roomId, Pageable pageable) {
        HistoryScope scope = resolveHistoryScope(userId, role);

        Collection<String> historyStatuses = ENDED_CONTRACT_STATUSES;
        if (statuses != null && !statuses.isEmpty()) {
            historyStatuses = statuses.stream()
                    .filter(ENDED_CONTRACT_STATUSES::contains)
                    .toList();
            if (historyStatuses.isEmpty()) {
                throw new AppException(ErrorCode.VALIDATION_FAILED,
                        "Lịch sử chỉ nhận hợp đồng đã kết thúc (hoàn tất, đã chấm dứt, đã huỷ).",
                        HttpStatus.BAD_REQUEST);
            }
        }

        String normalizedKeyword = PageRequestUtils.normalizeKeyword(keyword);
        String keywordPattern = normalizedKeyword.isEmpty()
                ? null
                : PageRequestUtils.escapeLikePattern(normalizedKeyword.toLowerCase(Locale.ROOT));
        LocalDateTime fromDateTime = fromDate == null ? null : fromDate.atStartOfDay();
        // "Đến ngày" là portal-ext inclusive: lấy hết ngày được chọn.
        LocalDateTime toDateTime = toDate == null ? null : toDate.plusDays(1).atStartOfDay();

        Pageable pageRequest = PageRequestUtils.sanitize(pageable, HISTORY_PAGE_SIZE,
                Sort.by(Sort.Direction.DESC, "startDate").and(Sort.by(Sort.Direction.DESC, "id")));

        Page<RentalContract> contracts = rentalContractRepository.findEndedContracts(
                scope.ownerId(), scope.renterId(), historyStatuses, keywordPattern,
                fromDateTime, toDateTime, roomId, pageRequest);

        return PageResponse.of(contracts.map(rentalContractMapper::toResponse));
    }

    private HistoryScope resolveHistoryScope(Long userId, String role) {
        if ("OWNER".equals(role)) {
            return new HistoryScope(userId, null);
        }
        if ("RENTER".equals(role)) {
            return new HistoryScope(null, userId);
        }
        throw new AppException(ErrorCode.AUTH_FORBIDDEN,
                "Bạn không có quyền xem lịch sử thuê phòng.", HttpStatus.FORBIDDEN);
    }

    private record HistoryScope(Long ownerId, Long renterId) {
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.List<rentalhub_be.entities.RentalContract> findByStatus(String status) {
        return rentalContractRepository.findByStatus(status);
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.List<rentalhub_be.entities.RentalContract> findByRoom_IdAndStatusIn(
            Long roomId, java.util.Collection<String> statuses) {
        return rentalContractRepository
                .findByRoom_IdAndStatusInOrderByCreatedAtDescIdDesc(roomId, statuses);
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.List<rentalhub_be.entities.RentalContract> findByOwner_IdAndStatusIn(
            Long ownerId, java.util.Collection<String> statuses) {
        return rentalContractRepository
                .findByOwner_IdAndStatusInOrderByCreatedAtDescIdDesc(ownerId, statuses);
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.List<rentalhub_be.dto.contracts.RentalContractResponse> getActiveContractsForRenter(
            Long renterId) {
        return rentalContractRepository
                .findByRenter_IdAndStatus(renterId, RentalContractStatus.ACTIVE)
                .stream()
                .map(rentalContractMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.List<rentalhub_be.dto.contracts.RentalContractResponse> getMyContractsForRenter(
            Long renterId) {
        return rentalContractRepository
                .findByRenter_IdOrderByCreatedAtDescIdDesc(renterId)
                .stream()
                .map(rentalContractMapper::toResponse)
                .toList();
    }
}
