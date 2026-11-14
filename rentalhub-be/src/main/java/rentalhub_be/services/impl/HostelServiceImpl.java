package rentalhub_be.services.impl;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rentalhub_be.ai.index.AiSearchIndexPublisher;
import rentalhub_be.common.constant.HostelStatus;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.common.util.PageRequestUtils;
import rentalhub_be.dto.hostels.CreateHostelRequest;
import rentalhub_be.dto.hostels.HostelResponse;
import rentalhub_be.dto.hostels.HostelRoomCount;
import rentalhub_be.dto.hostels.UpdateHostelLocationRequest;
import rentalhub_be.dto.hostels.UpdateHostelRequest;
import rentalhub_be.dto.hostels.UpdateHostelStatusRequest;
import rentalhub_be.entities.Hostel;
import rentalhub_be.entities.User;
import rentalhub_be.mapper.HostelMapper;
import rentalhub_be.repository.HostelRepository;
import rentalhub_be.repository.RoomRepository;
import rentalhub_be.repository.UserRepository;
import rentalhub_be.services.HostelService;

@Service
public class HostelServiceImpl implements HostelService {

    private static final int DEFAULT_PAGE_SIZE = 12;

    private final HostelRepository hostelRepository;
    private final UserRepository userRepository;
    private final RoomRepository roomRepository;
    private final HostelMapper hostelMapper;
    private final AiSearchIndexPublisher aiSearchIndexPublisher;

    public HostelServiceImpl(HostelRepository hostelRepository, UserRepository userRepository,
            RoomRepository roomRepository, HostelMapper hostelMapper,
            AiSearchIndexPublisher aiSearchIndexPublisher) {
        this.hostelRepository = hostelRepository;
        this.userRepository = userRepository;
        this.roomRepository = roomRepository;
        this.hostelMapper = hostelMapper;
        this.aiSearchIndexPublisher = aiSearchIndexPublisher;
    }

    @Override
    @Transactional
    public HostelResponse createHostel(Long ownerId, CreateHostelRequest request) {
        User owner = userRepository.findById(ownerId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND,
                        "Không tìm thấy chủ nhà trọ.", HttpStatus.NOT_FOUND));

        Hostel hostel = new Hostel();
        hostel.setOwner(owner);
        hostel.setName(request.name());
        hostel.setAddress(request.address());
        hostel.setWard(request.ward());
        hostel.setProvince(request.province());
        hostel.setLatitude(request.latitude());
        hostel.setLongitude(request.longitude());
        hostel.setDescription(request.description());
        hostel.setStatus(HostelStatus.ACTIVE);

        return toResponse(hostelRepository.save(hostel));
    }

    @Override
    @Transactional
    public HostelResponse updateLocation(Long ownerId, Long hostelId, UpdateHostelLocationRequest request) {
        Hostel hostel = hostelRepository.findById(hostelId)
                .orElseThrow(() -> new AppException(ErrorCode.HOSTEL_NOT_FOUND,
                        "Không tìm thấy nhà trọ.", HttpStatus.NOT_FOUND));

        if (hostel.getOwner() == null || !ownerId.equals(hostel.getOwner().getId())) {
            throw new AppException(ErrorCode.AUTH_FORBIDDEN,
                    "Bạn không có quyền cập nhật nhà trọ này.", HttpStatus.FORBIDDEN);
        }

        hostel.setLatitude(request.latitude());
        hostel.setLongitude(request.longitude());
        applyAddressIfPresent(hostel, request);
        hostel.setUpdatedAt(LocalDateTime.now());

        HostelResponse response = toResponse(hostelRepository.save(hostel));
        aiSearchIndexPublisher.hostelChanged(hostelId);
        return response;
    }

    /** Địa chỉ đi kèm vị trí đã xác nhận trên bản đồ; null nghĩa là giữ nguyên địa chỉ cũ. */
    private void applyAddressIfPresent(Hostel hostel, UpdateHostelLocationRequest request) {
        if (request.address() != null && !request.address().isBlank()) {
            hostel.setAddress(request.address().trim());
        }
        if (request.ward() != null) {
            hostel.setWard(blankToNull(request.ward()));
        }
        if (request.province() != null && !request.province().isBlank()) {
            hostel.setProvince(request.province().trim());
        }
    }

    private String blankToNull(String value) {
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private HostelResponse toResponse(Hostel hostel) {
        return hostelMapper.toResponse(hostel, roomRepository.countByHostel_Id(hostel.getId()));
    }

    private Map<Long, Long> roomCountsByHostelId(List<Hostel> hostels) {
        if (hostels.isEmpty()) {
            return Map.of();
        }

        List<Long> hostelIds = hostels.stream().map(Hostel::getId).toList();
        return roomRepository.countGroupedByHostelIds(hostelIds).stream()
                .collect(Collectors.toMap(HostelRoomCount::hostelId, HostelRoomCount::roomCount));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<HostelResponse> getMyHostels(Long ownerId, String keyword, Pageable pageable) {
        Pageable pageRequest = PageRequestUtils.sanitize(pageable, DEFAULT_PAGE_SIZE);
        String normalizedKeyword = PageRequestUtils.normalizeKeyword(keyword);
        Page<Hostel> hostels = normalizedKeyword.isEmpty()
                ? hostelRepository.findByOwner_Id(ownerId, pageRequest)
                : hostelRepository.searchByOwner(ownerId, normalizedKeyword, pageRequest);

        Map<Long, Long> roomCounts = roomCountsByHostelId(hostels.getContent());
        return PageResponse.of(hostels.map(hostel -> hostelMapper.toResponse(
                hostel, roomCounts.getOrDefault(hostel.getId(), 0L))));
    }

    @Override
    @Transactional(readOnly = true)
    public HostelResponse getMyHostel(Long ownerId, Long hostelId) {
        Hostel hostel = hostelRepository.findById(hostelId)
                .orElseThrow(() -> new AppException(ErrorCode.HOSTEL_NOT_FOUND,
                        "Không tìm thấy nhà trọ.", HttpStatus.NOT_FOUND));

        if (hostel.getOwner() == null || !ownerId.equals(hostel.getOwner().getId())) {
            throw new AppException(ErrorCode.AUTH_FORBIDDEN,
                    "Bạn không có quyền xem nhà trọ này.", HttpStatus.FORBIDDEN);
        }

        return toResponse(hostel);
    }

    @Override
    @Transactional
    public HostelResponse updateHostel(Long ownerId, Long hostelId, UpdateHostelRequest request) {
        Hostel hostel = hostelRepository.findById(hostelId)
                .orElseThrow(() -> new AppException(ErrorCode.HOSTEL_NOT_FOUND,
                        "Không tìm thấy nhà trọ.", HttpStatus.NOT_FOUND));

        if (hostel.getOwner() == null || !ownerId.equals(hostel.getOwner().getId())) {
            throw new AppException(ErrorCode.AUTH_FORBIDDEN,
                    "Bạn không có quyền cập nhật nhà trọ này.", HttpStatus.FORBIDDEN);
        }

        hostel.setName(request.name());
        hostel.setAddress(request.address());
        hostel.setWard(request.ward());
        hostel.setProvince(request.province());
        hostel.setLatitude(request.latitude());
        hostel.setLongitude(request.longitude());
        hostel.setDescription(request.description());
        hostel.setUpdatedAt(LocalDateTime.now());
        HostelResponse response = toResponse(hostelRepository.save(hostel));
        aiSearchIndexPublisher.hostelChanged(hostelId);
        return response;
    }

    @Override
    @Transactional
    public HostelResponse updateHostelStatus(Long ownerId, Long hostelId, UpdateHostelStatusRequest request) {
        Hostel hostel = hostelRepository.findById(hostelId)
                .orElseThrow(() -> new AppException(ErrorCode.HOSTEL_NOT_FOUND,
                        "Không tìm thấy nhà trọ.", HttpStatus.NOT_FOUND));

        if (hostel.getOwner() == null || !ownerId.equals(hostel.getOwner().getId())) {
            throw new AppException(ErrorCode.AUTH_FORBIDDEN,
                    "Bạn không có quyền thay đổi trạng thái nhà trọ này.", HttpStatus.FORBIDDEN);
        }

        String status = request.status();
        if (!HostelStatus.ACTIVE.equals(status) && !HostelStatus.INACTIVE.equals(status)) {
            throw new AppException(ErrorCode.VALIDATION_FAILED,
                    "Trạng thái chỉ nhận giá trị ACTIVE hoặc INACTIVE", HttpStatus.BAD_REQUEST);
        }

        if (!status.equals(hostel.getStatus())) {
            hostel.setStatus(status);
            hostel.setUpdatedAt(LocalDateTime.now());
            HostelResponse response = toResponse(hostelRepository.save(hostel));
            aiSearchIndexPublisher.hostelChanged(hostelId);
            return response;
        }

        return toResponse(hostel);
    }

    @Override
    @Transactional
    public void deleteHostel(Long ownerId, Long hostelId) {
        Hostel hostel = hostelRepository.findById(hostelId)
                .orElseThrow(() -> new AppException(ErrorCode.HOSTEL_NOT_FOUND,
                        "Không tìm thấy nhà trọ.", HttpStatus.NOT_FOUND));

        if (hostel.getOwner() == null || !ownerId.equals(hostel.getOwner().getId())) {
            throw new AppException(ErrorCode.AUTH_FORBIDDEN,
                    "Bạn không có quyền xoá nhà trọ này.", HttpStatus.FORBIDDEN);
        }
        try {
            hostelRepository.delete(hostel);
            hostelRepository.flush();
        } catch (DataIntegrityViolationException exception) {
            throw new AppException(ErrorCode.HOSTEL_DELETE_CONFLICT,
                    "Không thể xoá nhà trọ đang có phòng hoặc dữ liệu liên quan. Hãy xử lý trước khi xoá.",
                    HttpStatus.CONFLICT);
        }

        aiSearchIndexPublisher.hostelDeleted(hostelId);
    }
}
