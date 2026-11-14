package rentalhub_be.dto.rooms;

import java.util.List;

/**
 * Tiện ích của một phòng: trả về TOÀN BỘ danh mục tiện ích đang hoạt động kèm cờ {@code selected}
 * để giao diện chỉnh sửa hiển thị đúng trạng thái (tránh phải suy đoán từ mã).
 */
public record RoomAmenitiesResponse(
        Long roomId,
        List<AmenityOption> amenities) {

    public record AmenityOption(
            Long id,
            String code,
            String name,
            String category,
            boolean selected) {
    }
}
