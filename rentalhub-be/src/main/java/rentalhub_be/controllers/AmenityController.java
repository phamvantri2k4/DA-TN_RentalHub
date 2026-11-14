package rentalhub_be.controllers;

import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import rentalhub_be.common.response.SuccessResponse;
import rentalhub_be.dto.rooms.RoomAmenitiesResponse;
import rentalhub_be.entities.Amenity;
import rentalhub_be.repository.AmenityRepository;

/**
 * Danh mục tiện ích đang hoạt động — dùng cho biểu mẫu chọn tiện ích phòng. Chỉ đọc, chỉ trả mã
 * có thật trong bảng {@code Amenities} (không bịa tiện ích).
 */
@RestController
@RequestMapping("/api/amenities")
public class AmenityController {

    private final AmenityRepository amenityRepository;

    public AmenityController(AmenityRepository amenityRepository) {
        this.amenityRepository = amenityRepository;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('OWNER', 'ADMIN')")
    public ResponseEntity<SuccessResponse<List<RoomAmenitiesResponse.AmenityOption>>> listAmenities() {
        List<RoomAmenitiesResponse.AmenityOption> options = amenityRepository
                .findByActiveTrueOrderByCategoryAscNameAsc()
                .stream()
                .map(this::toOption)
                .toList();
        return ResponseEntity.ok(SuccessResponse.ok("Lấy danh mục tiện ích thành công", options));
    }

    private RoomAmenitiesResponse.AmenityOption toOption(Amenity amenity) {
        return new RoomAmenitiesResponse.AmenityOption(
                amenity.getId(), amenity.getCode(), amenity.getName(), amenity.getCategory(), false);
    }
}
