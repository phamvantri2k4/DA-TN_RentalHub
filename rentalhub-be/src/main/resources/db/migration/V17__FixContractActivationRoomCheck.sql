-- Sửa đồng bộ trạng thái khi kích hoạt hợp đồng:
-- Luồng chuẩn sau khi chấp nhận yêu cầu thuê là phòng chuyển RENTED và hợp đồng
-- nháp (DRAFT) giữ phòng (đúng tinh thần V13: phòng RENTED khi còn hợp đồng hiện tại).
-- Điều kiện cũ yêu cầu phòng phải AVAILABLE khiến hợp đồng không bao giờ kích hoạt
-- được trong luồng chuẩn (phòng đã RENTED do chính hợp đồng này giữ) -> kẹt DRAFT vĩnh viễn.
-- Điều kiện mới: chỉ yêu cầu yêu cầu thuê đã chấp nhận + đủ chữ ký hai bên;
-- việc chặn phòng trùng hợp đồng ACTIVE khác vẫn do Java kiểm tra trước khi lưu.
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
       AND (
           NOT EXISTS (
        SELECT 1
        FROM `RentalRequests` AS `rr`
        INNER JOIN `Rooms` AS `r` ON `r`.`Id` = `rr`.`RoomId`
        INNER JOIN `Hostels` AS `h` ON `h`.`Id` = `r`.`HostelId`
        WHERE `rr`.`Id` = NEW.RentalRequestId
          AND `rr`.`RoomId` = NEW.RoomId
          AND `rr`.`RenterId` = NEW.RenterId
          AND `rr`.`RequestType` = 'RENT'
          AND `rr`.`Status` = 'ACCEPTED'
          AND `h`.`OwnerId` = NEW.OwnerId
           )
           OR NOT EXISTS (SELECT 1 FROM `ContractSignatures` WHERE `RentalContractId` = NEW.Id AND `SignerRole` = 'OWNER')
           OR NOT EXISTS (SELECT 1 FROM `ContractSignatures` WHERE `RentalContractId` = NEW.Id AND `SignerRole` = 'RENTER')
       ) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'An active contract requires an accepted rent request from the renter and its current owner';
    END IF;
    IF NEW.RentalRequestId <> OLD.RentalRequestId
       OR NEW.RoomId <> OLD.RoomId
       OR NEW.OwnerId <> OLD.OwnerId
       OR NEW.RenterId <> OLD.RenterId THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Contract parties and room cannot be changed after contract creation';
    END IF;
END$$

DELIMITER ;
