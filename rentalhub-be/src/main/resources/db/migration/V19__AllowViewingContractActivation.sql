-- Hợp đồng có thể được tạo từ 2 luồng, đều yêu cầu yêu cầu thuê đã ACCEPTED:
-- 1. Chấp nhận yêu cầu thuê trực tiếp (RequestType = 'RENT').
-- 2. Xác nhận thuê sau khi xem phòng (RequestType = 'VIEWING', xem RentalRequestServiceImpl#confirmRental).
-- Trigger V17/V18 chỉ chấp nhận 'RENT' khiến hợp đồng từ luồng xem phòng
-- không bao giờ kích hoạt được (kẹt DRAFT, phòng bị giữ vĩnh viễn).
-- Cho phép cả hai loại yêu cầu, vẫn yêu cầu trạng thái ACCEPTED và đúng chủ trọ.
DELIMITER $$

DROP TRIGGER IF EXISTS `TR_RentalContracts_RequireAcceptedRequest_Update`$$

CREATE TRIGGER `TR_RentalContracts_RequireAcceptedRequest_Update`
BEFORE UPDATE ON `RentalContracts`
FOR EACH ROW
BEGIN
    IF (OLD.Status = 'DRAFT' AND NEW.Status NOT IN ('DRAFT', 'PENDING_SIGNATURE', 'ACTIVE', 'CANCELLED'))
       OR (OLD.Status = 'PENDING_SIGNATURE' AND NEW.Status NOT IN ('PENDING_SIGNATURE', 'ACTIVE', 'CANCELLED'))
       OR (OLD.Status = 'ACTIVE' AND NEW.Status NOT IN ('ACTIVE', 'COMPLETED', 'TERMINATED'))
       OR (OLD.Status IN ('COMPLETED', 'CANCELLED', 'TERMINATED') AND NEW.Status <> OLD.Status) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Invalid rental contract status transition';
    END IF;
    IF NEW.Status = 'ACTIVE'
       AND OLD.Status <> 'ACTIVE'
       AND NOT EXISTS (
        SELECT 1
        FROM `RentalRequests` AS `rr`
        INNER JOIN `Rooms` AS `r` ON `r`.`Id` = `rr`.`RoomId`
        INNER JOIN `Hostels` AS `h` ON `h`.`Id` = `r`.`HostelId`
        WHERE `rr`.`Id` = NEW.RentalRequestId
          AND `rr`.`RoomId` = NEW.RoomId
          AND `rr`.`RenterId` = NEW.RenterId
          AND `rr`.`RequestType` IN ('RENT', 'VIEWING')
          AND `rr`.`Status` = 'ACCEPTED'
          AND `h`.`OwnerId` = NEW.OwnerId
       ) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'An active contract requires an accepted rent or confirmed viewing request from the renter and its current owner';
    END IF;
    IF NEW.RentalRequestId <> OLD.RentalRequestId
       OR NEW.RoomId <> OLD.RoomId
       OR NEW.OwnerId <> OLD.OwnerId
       OR NEW.RenterId <> OLD.RenterId THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Contract parties and room cannot be changed after contract creation';
    END IF;
END$$

DELIMITER ;
