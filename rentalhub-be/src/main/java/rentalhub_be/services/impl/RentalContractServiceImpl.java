package rentalhub_be.services.impl;

import java.time.LocalDateTime;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rentalhub_be.common.constant.RentalContractStatus;
import rentalhub_be.common.constant.RentalRequestStatus;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.common.util.ContractTemplateRenderer;
import rentalhub_be.dto.contracts.CreateContractRequest;
import rentalhub_be.dto.contracts.RentalContractResponse;
import rentalhub_be.dto.contracts.UpdateContractRequest;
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

        if (rentalContractRepository.existsByRentalRequest_Id(request.rentalRequestId())) {
            throw new AppException(ErrorCode.RENTAL_CONTRACT_ALREADY_EXISTS,
                    "Yêu cầu thuê này đã có hợp đồng.", HttpStatus.CONFLICT);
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
     * Trả về hợp đồng của yêu cầu thuê; chưa có thì tự sinh từ mẫu chuẩn theo
     * thông tin của yêu cầu (đảm bảo mỗi giao dịch thuê luôn có hợp đồng xem được).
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
}
