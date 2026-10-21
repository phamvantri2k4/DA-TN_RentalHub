package rentalhub_be.services.impl;

import java.time.LocalDateTime;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rentalhub_be.common.constant.HostelStatus;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.dto.hostels.CreateHostelRequest;
import rentalhub_be.dto.hostels.HostelResponse;
import rentalhub_be.dto.hostels.UpdateHostelLocationRequest;
import rentalhub_be.entities.Hostel;
import rentalhub_be.entities.User;
import rentalhub_be.mapper.HostelMapper;
import rentalhub_be.repository.HostelRepository;
import rentalhub_be.repository.UserRepository;
import rentalhub_be.services.HostelService;

@Service
public class HostelServiceImpl implements HostelService {

    private final HostelRepository hostelRepository;
    private final UserRepository userRepository;
    private final HostelMapper hostelMapper;

    public HostelServiceImpl(HostelRepository hostelRepository, UserRepository userRepository,
            HostelMapper hostelMapper) {
        this.hostelRepository = hostelRepository;
        this.userRepository = userRepository;
        this.hostelMapper = hostelMapper;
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

        return hostelMapper.toResponse(hostelRepository.save(hostel));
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

        return hostelMapper.toResponse(hostelRepository.save(hostel));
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
}
