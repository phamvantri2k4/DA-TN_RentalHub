-- Người thuê chính lấy từ hợp đồng; tính năng nhập tay chỉ dùng để thêm
-- người ở chung (2, 3 người cùng phòng). Một phòng có thể có nhiều bản ghi
-- ACTIVE nên bỏ ràng buộc "một người thuê ACTIVE mỗi phòng" của V14.
ALTER TABLE `RoomTenantAssignments` DROP COLUMN `ActiveRoomId`;
