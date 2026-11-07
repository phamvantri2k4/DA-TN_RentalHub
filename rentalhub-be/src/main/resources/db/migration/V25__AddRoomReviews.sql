-- Tính năng đánh giá uy tín chủ trọ (Room Reviews):
-- Bảng `Reviews` đã tồn tại từ V1 (ReviewerUserId, OwnerRating, trigger yêu cầu
-- hợp đồng COMPLETED). Migration này đưa bảng về schema đích khớp Entity Review:
--   * Giữ ReviewerUserId (người đánh giá) — tự suy ra từ hợp đồng, không nhận từ client.
--   * OwnerId: chủ trọ được đánh giá, suy ra từ hợp đồng, FK RESTRICT tới Users.
--   * RoomId/RoomName: snapshot tham chiếu lịch sử, KHÔNG FK — xóa phòng/bài đăng
--     không ảnh hưởng review.
--   * Status: VISIBLE/HIDDEN cho kiểm duyệt — không xóa dữ liệu gốc.
--   * Bỏ 2 trigger cũ (chỉ cho đánh giá hợp đồng COMPLETED): điều kiện đánh giá
--     do backend kiểm tra (ACTIVE/COMPLETED/TERMINATED + thuê thực tế >= 3 tháng
--     + mỗi hợp đồng một review qua unique index).
--   * Tạo lại view OwnerReputationSummaries: tính AVG(Rating) theo OwnerId trực
--     tiếp (view cũ tính theo OwnerRating qua join hợp đồng).
-- Bảng không có dữ liệu (tính năng mới) nên drop + tạo lại là an toàn; trigger
-- gắn với bảng tự mất khi drop.
DROP TABLE IF EXISTS `Reviews`;

CREATE TABLE `Reviews` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `RentalContractId` BIGINT UNSIGNED NOT NULL,
    `ReviewerUserId` BIGINT UNSIGNED NOT NULL,
    `OwnerId` BIGINT UNSIGNED NOT NULL,
    `Rating` TINYINT UNSIGNED NOT NULL,
    `OwnerRating` TINYINT UNSIGNED NULL,
    `Comment` TEXT NOT NULL,
    `Status` VARCHAR(20) NOT NULL DEFAULT 'VISIBLE',
    `RoomId` BIGINT UNSIGNED NULL COMMENT 'Snapshot tham chiếu lịch sử, không FK',
    `RoomName` VARCHAR(150) NULL COMMENT 'Snapshot tên phòng tại thời điểm đánh giá',
    `CreatedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    `UpdatedAt` DATETIME(6) NULL,
    CONSTRAINT `PK_Reviews` PRIMARY KEY (`Id`),
    CONSTRAINT `UQ_Reviews_RentalContractId` UNIQUE (`RentalContractId`),
    CONSTRAINT `CK_Reviews_Rating` CHECK (`Rating` BETWEEN 1 AND 5),
    CONSTRAINT `CK_Reviews_OwnerRating` CHECK (`OwnerRating` IS NULL OR `OwnerRating` BETWEEN 1 AND 5),
    CONSTRAINT `CK_Reviews_Status` CHECK (`Status` IN ('VISIBLE', 'HIDDEN')),
    CONSTRAINT `FK_Reviews_RentalContracts_ContractId`
        FOREIGN KEY (`RentalContractId`) REFERENCES `RentalContracts` (`Id`) ON DELETE RESTRICT,
    CONSTRAINT `FK_Reviews_Users_ReviewerUserId`
        FOREIGN KEY (`ReviewerUserId`) REFERENCES `Users` (`Id`) ON DELETE RESTRICT,
    CONSTRAINT `FK_Reviews_Users_OwnerId`
        FOREIGN KEY (`OwnerId`) REFERENCES `Users` (`Id`) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE INDEX `IX_Reviews_OwnerId_Status` ON `Reviews` (`OwnerId`, `Status`);
CREATE INDEX `IX_Reviews_ReviewerUserId` ON `Reviews` (`ReviewerUserId`);

CREATE OR REPLACE VIEW `OwnerReputationSummaries` AS
SELECT
    `u`.`Id` AS `OwnerId`,
    COUNT(`rv`.`Id`) AS `ReviewCount`,
    CAST(AVG(`rv`.`Rating`) AS DECIMAL(4, 2)) AS `AverageRating`
FROM `Users` AS `u`
INNER JOIN `Accounts` AS `a` ON `a`.`Id` = `u`.`AccountId` AND `a`.`Role` = 'OWNER'
LEFT JOIN `Reviews` AS `rv` ON `rv`.`OwnerId` = `u`.`Id`
GROUP BY `u`.`Id`;
