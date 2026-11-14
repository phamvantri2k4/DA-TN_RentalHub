-- Cờ "đã đọc" cho yêu cầu thuê: khi chủ trọ đã xem, số thông báo sẽ mất.
ALTER TABLE `RentalRequests`
    ADD COLUMN `IsRead` TINYINT(1) NOT NULL DEFAULT 0 AFTER `Status`,
    ADD CONSTRAINT `CK_RentalRequests_IsRead` CHECK (`IsRead` IN (0, 1));
