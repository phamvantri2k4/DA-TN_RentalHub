package rentalhub_be.services.impl;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rentalhub_be.ai.index.AiSearchIndexPublisher;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.dto.rooms.RoomAmenitiesResponse;
import rentalhub_be.dto.rooms.UpdateRoomAmenitiesRequest;
import rentalhub_be.entities.Amenity;
import rentalhub_be.entities.RoomAmenity;
import rentalhub_be.repository.AmenityRepository;
import rentalhub_be.repository.RoomAmenityRepository;
import rentalhub_be.services.RoomAmenityService;
import rentalhub_be.services.RoomService;

@Service
public class RoomAmenityServiceImpl implements RoomAmenityService {

    private final RoomService roomService;
    private final AmenityRepository amenityRepository;
    private final RoomAmenityRepository roomAmenityRepository;
    private final AiSearchIndexPublisher aiSearchIndexPublisher;

    public RoomAmenityServiceImpl(
            RoomService roomService,
            AmenityRepository amenityRepository,
            RoomAmenityRepository roomAmenityRepository,
            AiSearchIndexPublisher aiSearchIndexPublisher) {
        this.roomService = roomService;
        this.amenityRepository = amenityRepository;
        this.roomAmenityRepository = roomAmenityRepository;
        this.aiSearchIndexPublisher = aiSearchIndexPublisher;
    }

    @Override
    @Transactional(readOnly = true)
    public RoomAmenitiesResponse getRoomAmenities(Long ownerId, Long roomId) {
        roomService.getOwnedRoom(ownerId, roomId, "Bạn không có quyền xem tiện ích phòng này.");
        List<Amenity> catalog = amenityRepository.findByActiveTrueOrderByCategoryAscNameAsc();
        Set<Long> selected = roomAmenityRepository.findByRoomId(roomId).stream()
                .map(RoomAmenity::getAmenityId)
                .collect(Collectors.toSet());
        return toResponse(roomId, catalog, selected);
    }

    @Override
    @Transactional
    public RoomAmenitiesResponse updateRoomAmenities(
            Long ownerId, Long roomId, UpdateRoomAmenitiesRequest request) {
        roomService.getOwnedRoom(ownerId, roomId, "Bạn không có quyền cập nhật tiện ích phòng này.");

        List<Amenity> catalog = amenityRepository.findByActiveTrueOrderByCategoryAscNameAsc();
        Map<String, Long> idByCode = new LinkedHashMap<>();
        for (Amenity amenity : catalog) {
            idByCode.putIfAbsent(amenity.getCode().toUpperCase(Locale.ROOT), amenity.getId());
        }

        // Chuẩn hoá + khử trùng lặp; giữ thứ tự người dùng gửi lên.
        Set<String> codes = new LinkedHashSet<>();
        for (String raw : request.amenities()) {
            if (raw == null || raw.isBlank()) {
                continue;
            }
            codes.add(raw.trim().toUpperCase(Locale.ROOT));
        }

        List<String> unknown = codes.stream().filter(code -> !idByCode.containsKey(code)).toList();
        if (!unknown.isEmpty()) {
            throw new AppException(ErrorCode.ROOM_AMENITY_NOT_FOUND,
                    "Tiện ích không tồn tại hoặc đã ngừng dùng: " + String.join(", ", unknown),
                    HttpStatus.BAD_REQUEST);
        }

        // Thay thế tập tiện ích (idempotent): xoá hết rồi ghi lại đúng tập mới.
        roomAmenityRepository.deleteByRoomId(roomId);
        roomAmenityRepository.flush();

        List<RoomAmenity> links = codes.stream().map(code -> {
            RoomAmenity link = new RoomAmenity();
            link.setRoomId(roomId);
            link.setAmenityId(idByCode.get(code));
            return link;
        }).toList();
        if (!links.isEmpty()) {
            roomAmenityRepository.saveAll(links);
        }

        // Tiện ích nằm trong tài liệu AI (ngữ nghĩa) → đồng bộ lại tài liệu của phòng.
        aiSearchIndexPublisher.roomChanged(roomId);

        Set<Long> selected = codes.stream().map(idByCode::get).collect(Collectors.toSet());
        return toResponse(roomId, catalog, selected);
    }

    private RoomAmenitiesResponse toResponse(Long roomId, List<Amenity> catalog, Set<Long> selected) {
        List<RoomAmenitiesResponse.AmenityOption> options = catalog.stream()
                .map(amenity -> new RoomAmenitiesResponse.AmenityOption(
                        amenity.getId(),
                        amenity.getCode(),
                        amenity.getName(),
                        amenity.getCategory(),
                        selected.contains(amenity.getId())))
                .toList();
        return new RoomAmenitiesResponse(roomId, options);
    }
}
