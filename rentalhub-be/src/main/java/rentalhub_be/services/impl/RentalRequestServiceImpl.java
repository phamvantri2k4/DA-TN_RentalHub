package rentalhub_be.services.impl;

import java.util.Locale;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rentalhub_be.common.constant.RentalRequestStatus;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.common.util.PageRequestUtils;
import rentalhub_be.dto.rentalrequests.CreateRentalRequest;
import rentalhub_be.dto.rentalrequests.RentalRequestResponse;
import rentalhub_be.entities.RentalRequest;
import rentalhub_be.entities.Room;
import rentalhub_be.entities.User;
import rentalhub_be.mapper.RentalRequestMapper;
import rentalhub_be.repository.RentalRequestRepository;
import rentalhub_be.repository.UserRepository;
import rentalhub_be.services.RentalRequestService;
import rentalhub_be.services.RoomService;

@Service
public class RentalRequestServiceImpl implements RentalRequestService {

    private static final int DEFAULT_PAGE_SIZE = 9;
    private static final Sort SENT_AT_SORT = Sort.by(Sort.Direction.DESC, "sentAt")
            .and(Sort.by(Sort.Direction.DESC, "id"));

    private final RentalRequestRepository rentalRequestRepository;
    private final UserRepository userRepository;
    private final RoomService roomService;
    private final RentalRequestMapper rentalRequestMapper;

    public RentalRequestServiceImpl(RentalRequestRepository rentalRequestRepository,
            UserRepository userRepository, RoomService roomService,
            RentalRequestMapper rentalRequestMapper) {
        this.rentalRequestRepository = rentalRequestRepository;
        this.userRepository = userRepository;
        this.roomService = roomService;
        this.rentalRequestMapper = rentalRequestMapper;
    }

    @Override
    @Transactional
    public RentalRequestResponse createRentalRequest(Long renterId, CreateRentalRequest request) {
        if (rentalRequestRepository.existsByRenter_IdAndRoom_IdAndRequestTypeAndStatusIn(
                renterId, request.roomId(), request.requestType(),
                RentalRequestStatus.ACTIVE_STATUSES)) {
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

        return rentalRequestMapper.toResponse(rentalRequestRepository.saveAndFlush(rentalRequest));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<RentalRequestResponse> getRentalRequests(
            Long userId, String role, String status, Pageable pageable) {
        Pageable pageRequest = PageRequestUtils.sanitize(pageable, DEFAULT_PAGE_SIZE, SENT_AT_SORT);
        String normalizedStatus = normalizeStatus(status);

        Page<RentalRequest> requests;
        if ("OWNER".equals(role)) {
            requests = normalizedStatus == null
                    ? rentalRequestRepository.findByRoom_Hostel_Owner_Id(userId, pageRequest)
                    : rentalRequestRepository.findByRoom_Hostel_Owner_IdAndStatus(
                            userId, normalizedStatus, pageRequest);
        } else {
            requests = normalizedStatus == null
                    ? rentalRequestRepository.findByRenter_Id(userId, pageRequest)
                    : rentalRequestRepository.findByRenter_IdAndStatus(
                            userId, normalizedStatus, pageRequest);
        }

        return PageResponse.of(requests.map(rentalRequestMapper::toResponse));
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
}
