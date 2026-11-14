package rentalhub_be.services;

import rentalhub_be.dto.rooms.RoomAmenitiesResponse;
import rentalhub_be.dto.rooms.UpdateRoomAmenitiesRequest;

/**
 * Quản lý tiện ích phòng (bảng {@code RoomAmenities}). Đây là lớp còn thiếu khiến tiện ích phòng
 * chưa bao giờ được lưu, nên tìm kiếm tiện ích luôn rỗng. Mọi thay đổi đều phát sự kiện đồng bộ
 * chỉ mục AI để tài liệu ngữ nghĩa và bộ lọc có cấu trúc cùng cập nhật.
 */
public interface RoomAmenityService {

    RoomAmenitiesResponse getRoomAmenities(Long ownerId, Long roomId);

    RoomAmenitiesResponse updateRoomAmenities(Long ownerId, Long roomId, UpdateRoomAmenitiesRequest request);
}
