-- Dữ liệu cũ có thể còn phòng RENTED sau khi hợp đồng đã huỷ/hoàn tất
-- hoặc sau khi chỉ xác nhận xem phòng. Phòng chỉ được coi là đang thuê khi
-- còn hợp đồng hiện tại (ACTIVE, PENDING_SIGNATURE hoặc DRAFT).
UPDATE `Rooms` AS `r`
SET `r`.`Status` = 'AVAILABLE',
    `r`.`UpdatedAt` = CURRENT_TIMESTAMP(6)
WHERE `r`.`Status` = 'RENTED'
  AND NOT EXISTS (
      SELECT 1
      FROM `RentalContracts` AS `c`
      WHERE `c`.`RoomId` = `r`.`Id`
        AND `c`.`Status` IN ('ACTIVE', 'PENDING_SIGNATURE', 'DRAFT')
  );

-- Mở lại tin đăng tương ứng để phòng vừa trả về AVAILABLE lại hiển thị công khai.
UPDATE `Posts` AS `p`
INNER JOIN `Rooms` AS `r` ON `r`.`Id` = `p`.`RoomId`
SET `p`.`Status` = 'PUBLISHED',
    `p`.`UpdatedAt` = CURRENT_TIMESTAMP(6)
WHERE `p`.`Status` = 'RENTED'
  AND `r`.`Status` = 'AVAILABLE'
  AND NOT EXISTS (
      SELECT 1
      FROM `RentalContracts` AS `c`
      WHERE `c`.`RoomId` = `r`.`Id`
        AND `c`.`Status` IN ('ACTIVE', 'PENDING_SIGNATURE', 'DRAFT')
  );
