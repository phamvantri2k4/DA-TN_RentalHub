package rentalhub_be.services.impl;

import java.time.LocalDateTime;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rentalhub_be.common.constant.RoomStatus;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.dto.rooms.CreateRoomRequest;
import rentalhub_be.dto.rooms.RoomResponse;
import rentalhub_be.dto.rooms.UpdateRoomRequest;
import rentalhub_be.dto.rooms.UpdateRoomStatusRequest;
import rentalhub_be.entities.Hostel;
import rentalhub_be.entities.Room;
import rentalhub_be.entities.RoomImage;
import rentalhub_be.mapper.RoomMapper;
import rentalhub_be.repository.HostelRepository;
import rentalhub_be.repository.RoomImageRepository;
import rentalhub_be.repository.RoomRepository;
import rentalhub_be.services.RoomImageStorageService;
import rentalhub_be.services.RoomService;

@Service
public class RoomServiceImpl implements RoomService {

    private final RoomRepository roomRepository;
    private final HostelRepository hostelRepository;
    private final RoomMapper roomMapper;
    private final RoomImageRepository roomImageRepository;
    private final RoomImageStorageService roomImageStorageService;

    public RoomServiceImpl(RoomRepository roomRepository, HostelRepository hostelRepository,
            RoomMapper roomMapper, RoomImageRepository roomImageRepository,
            RoomImageStorageService roomImageStorageService) {
        this.roomRepository = roomRepository;
        this.hostelRepository = hostelRepository;
        this.roomMapper = roomMapper;
        this.roomImageRepository = roomImageRepository;
        this.roomImageStorageService = roomImageStorageService;
    }

    @Override
    @Transactional
    public RoomResponse createRoom(Long ownerId, CreateRoomRequest request) {
        Hostel hostel = getOwnedHostel(ownerId, request.hostelId(),
                "Bạn không có quyền tạo phòng trong nhà trọ này.");

        if (roomRepository.existsByHostel_IdAndName(hostel.getId(), request.name())) {
            throw new AppException(ErrorCode.ROOM_NAME_EXISTS,
                    "Tên phòng đã tồn tại trong nhà trọ này.", HttpStatus.CONFLICT);
        }

        Room room = new Room();
        room.setHostel(hostel);
        room.setName(request.name());
        room.setDescription(request.description());
        room.setPrice(request.price());
        room.setDeposit(request.deposit());
        room.setArea(request.area());
        room.setStatus(RoomStatus.AVAILABLE);

        try {
            return roomMapper.toResponse(roomRepository.saveAndFlush(room));
        } catch (DataIntegrityViolationException exception) {
            throw new AppException(ErrorCode.ROOM_NAME_EXISTS,
                    "Tên phòng đã tồn tại trong nhà trọ này.", HttpStatus.CONFLICT);
        }
    }

    @Override
    @Transactional
    public RoomResponse updateRoom(Long ownerId, Long roomId, UpdateRoomRequest request) {
        Room room = getOwnedRoom(ownerId, roomId, "Bạn không có quyền cập nhật phòng này.");

        if (roomRepository.existsByHostel_IdAndNameAndIdNot(
                room.getHostel().getId(), request.name(), roomId)) {
            throw new AppException(ErrorCode.ROOM_NAME_EXISTS,
                    "Tên phòng đã tồn tại trong nhà trọ này.", HttpStatus.CONFLICT);
        }

        room.setName(request.name());
        room.setDescription(request.description());
        room.setPrice(request.price());
        room.setDeposit(request.deposit());
        room.setArea(request.area());
        room.setUpdatedAt(LocalDateTime.now());

        try {
            return roomMapper.toResponse(roomRepository.saveAndFlush(room));
        } catch (DataIntegrityViolationException exception) {
            throw new AppException(ErrorCode.ROOM_NAME_EXISTS,
                    "Tên phòng đã tồn tại trong nhà trọ này.", HttpStatus.CONFLICT);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public RoomResponse getMyRoom(Long ownerId, Long roomId) {
        return roomMapper.toResponse(
                getOwnedRoom(ownerId, roomId, "Bạn không có quyền xem phòng này."));
    }

    @Override
    @Transactional(readOnly = true)
    public List<RoomResponse> getMyHostelRooms(Long ownerId, Long hostelId) {
        getOwnedHostel(ownerId, hostelId, "Bạn không có quyền xem phòng của nhà trọ này.");

        return roomRepository.findByHostel_IdOrderByCreatedAtAscIdAsc(hostelId).stream()
                .map(roomMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public void deleteRoom(Long ownerId, Long roomId) {
        Room room = getOwnedRoom(ownerId, roomId, "Bạn không có quyền xoá phòng này.");
        List<RoomImage> images = roomImageRepository.findByRoom_IdOrderBySortOrderAscIdAsc(roomId);

        try {
            roomRepository.delete(room);
            roomRepository.flush();
        } catch (DataIntegrityViolationException exception) {
            throw new AppException(ErrorCode.ROOM_DELETE_CONFLICT,
                    "Không thể xoá phòng đang có bài đăng, yêu cầu thuê hoặc hợp đồng thuê liên quan. Hãy xử lý trước khi xoá.",
                    HttpStatus.CONFLICT);
        }

        images.forEach(image -> roomImageStorageService.delete(image.getDeleteUrl()));
    }

    @Override
    @Transactional
    public RoomResponse updateRoomStatus(Long ownerId, Long roomId, UpdateRoomStatusRequest request) {
        Room room = getOwnedRoom(ownerId, roomId, "Bạn không có quyền thay đổi trạng thái phòng này.");

        String status = request.status();
        if (!RoomStatus.AVAILABLE.equals(status)
                && !RoomStatus.RENTED.equals(status)
                && !RoomStatus.UNAVAILABLE.equals(status)) {
            throw new AppException(ErrorCode.VALIDATION_FAILED,
                    "Trạng thái chỉ nhận giá trị AVAILABLE, RENTED hoặc UNAVAILABLE",
                    HttpStatus.BAD_REQUEST);
        }

        if (status.equals(room.getStatus())) {
            return roomMapper.toResponse(room);
        }

        if (roomRepository.countActiveContractsByRoomId(roomId) > 0) {
            throw new AppException(ErrorCode.ROOM_STATUS_UPDATE_CONFLICT,
                    "Phòng đang có hợp đồng thuê hiệu lực. Vui lòng kết thúc hợp đồng trước khi đổi trạng thái.",
                    HttpStatus.CONFLICT);
        }

        room.setStatus(status);
        room.setUpdatedAt(LocalDateTime.now());
        return roomMapper.toResponse(roomRepository.saveAndFlush(room));
    }

    @Override
    @Transactional(readOnly = true)
    public Room getOwnedRoom(Long ownerId, Long roomId, String forbiddenMessage) {
        Room room = roomRepository.findById(roomId)
                .orElseThrow(() -> new AppException(ErrorCode.ROOM_NOT_FOUND,
                        "Không tìm thấy phòng.", HttpStatus.NOT_FOUND));

        Hostel hostel = room.getHostel();
        if (hostel == null || hostel.getOwner() == null || !ownerId.equals(hostel.getOwner().getId())) {
            throw new AppException(ErrorCode.AUTH_FORBIDDEN, forbiddenMessage, HttpStatus.FORBIDDEN);
        }

        return room;
    }

    private Hostel getOwnedHostel(Long ownerId, Long hostelId, String forbiddenMessage) {
        Hostel hostel = hostelRepository.findById(hostelId)
                .orElseThrow(() -> new AppException(ErrorCode.HOSTEL_NOT_FOUND,
                        "Không tìm thấy nhà trọ.", HttpStatus.NOT_FOUND));

        if (hostel.getOwner() == null || !ownerId.equals(hostel.getOwner().getId())) {
            throw new AppException(ErrorCode.AUTH_FORBIDDEN, forbiddenMessage, HttpStatus.FORBIDDEN);
        }

        return hostel;
    }
}
