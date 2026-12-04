-- Loại bỏ tính năng "Đặt lịch xem phòng" (RequestType = 'VIEWING'):
-- chủ trọ quyết định chỉ giữ lại yêu cầu thuê trực tiếp (RENT) và yêu cầu
-- trả phòng (MOVE_OUT), không còn khái niệm lịch hẹn xem phòng.
--
-- Xử lý dữ liệu cũ:
--   * Yêu cầu VIEWING CHƯA có hợp đồng (chỉ là lịch hẹn, giao dịch không xảy
--     ra) → xoá hẳn. Không chuyển thành RENT vì sai ngữ nghĩa.
--   * Yêu cầu VIEWING ĐÃ có hợp đồng (luồng confirmRental cũ: thuê thật đã
--     được xác nhận sau khi xem phòng) → giữ nguyên hợp đồng và lịch sử thanh
--     toán/đánh giá đằng sau, chỉ đổi loại yêu cầu thành 'RENT' vì về bản chất
--     đó đã là một giao dịch thuê hoàn tất.
--
-- Cột RequestType là VARCHAR với CHECK constraint (không phải native ENUM của
-- MySQL), nên chỉ cần dựng lại CHECK mới không chứa 'VIEWING'.
DELIMITER $$

-- FK tổng hợp (RentalRequestId, RoomId, RenterId) chặn xoá yêu cầu có hợp đồng.
ALTER TABLE `RentalContracts`
    DROP FOREIGN KEY `FK_RentalContracts_RentalRequests_Request_Room_Renter`$$

-- Vẫn giữ ràng buộc tham chiếu đơn giản để dữ liệu hợp đồng nhất quán.
ALTER TABLE `RentalContracts`
    ADD CONSTRAINT `FK_RentalContracts_RentalRequests_Request`
    FOREIGN KEY (`RentalRequestId`) REFERENCES `RentalRequests` (`Id`)$$

-- Yêu cầu xem phòng đã trở thành giao dịch thuê thật → ghi nhận là RENT.
UPDATE `RentalRequests` AS `rr`
SET `rr`.`RequestType` = 'RENT'
WHERE `rr`.`RequestType` = 'VIEWING'
  AND EXISTS (
      SELECT 1 FROM `RentalContracts` AS `rc` WHERE `rc`.`RentalRequestId` = `rr`.`Id`
  )$$

-- Xoá các lịch hẹn xem phòng chưa dẫn đến hợp đồng.
DELETE FROM `RentalRequests` WHERE `RequestType` = 'VIEWING'$$

ALTER TABLE `RentalRequests`
    DROP CONSTRAINT `CK_RentalRequests_Type`$$

ALTER TABLE `RentalRequests`
    ADD CONSTRAINT `CK_RentalRequests_Type`
    CHECK (`RequestType` IN ('RENT', 'MOVE_OUT'))$$

DELIMITER ;
