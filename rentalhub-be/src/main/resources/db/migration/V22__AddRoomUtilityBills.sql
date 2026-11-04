-- Tính năng điện nước (Room Utility Bills): mỗi kỳ thanh toán của mỗi phòng có
-- đúng một bản ghi tính điện nước. Đơn giá, số người thuê và chỉ số điện được
-- chốt (snapshot) tại thời điểm tính để lịch sử không đổi khi dữ liệu phòng
-- hoặc người thuê thay đổi. Chỉ số đầu kỳ của kỳ sau tự lấy từ cuối kỳ trước.
-- Lưu ý: bảng `UtilityBills` (hoá đơn theo hợp đồng) đã tồn tại từ V1 nên bảng
-- mới cho tính năng này dùng tên `RoomUtilityBills` riêng theo phòng/kỳ.
CREATE TABLE `RoomUtilityBills` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `RoomId` BIGINT UNSIGNED NOT NULL,
    `OwnerId` BIGINT UNSIGNED NOT NULL COMMENT 'Owner snapshot for authorization and history',
    `PeriodMonth` TINYINT UNSIGNED NOT NULL,
    `PeriodYear` SMALLINT UNSIGNED NOT NULL,
    `PreviousElectricityIndex` DECIMAL(12, 2) NOT NULL COMMENT 'Chỉ số điện đầu kỳ',
    `CurrentElectricityIndex` DECIMAL(12, 2) NOT NULL COMMENT 'Chỉ số điện cuối kỳ',
    `ElectricityUnitPrice` DECIMAL(18, 2) NOT NULL COMMENT 'Đơn giá điện VNĐ/kWh',
    `WaterUnitPrice` DECIMAL(18, 2) NOT NULL COMMENT 'Đơn giá nước VNĐ/người/tháng',
    `TenantCount` INT UNSIGNED NOT NULL COMMENT 'Số người thuê chốt tại thời điểm tính',
    `ElectricityAmount` DECIMAL(18, 2) NOT NULL,
    `WaterAmount` DECIMAL(18, 2) NOT NULL,
    `TotalAmount` DECIMAL(18, 2) NOT NULL,
    `CreatedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    `UpdatedAt` DATETIME(6) NULL,
    CONSTRAINT `PK_RoomUtilityBills` PRIMARY KEY (`Id`),
    CONSTRAINT `UQ_RoomUtilityBills_RoomPeriod` UNIQUE (`RoomId`, `PeriodMonth`, `PeriodYear`),
    CONSTRAINT `FK_RoomUtilityBills_Rooms_RoomId` FOREIGN KEY (`RoomId`) REFERENCES `Rooms` (`Id`) ON DELETE RESTRICT,
    CONSTRAINT `FK_RoomUtilityBills_Users_OwnerId` FOREIGN KEY (`OwnerId`) REFERENCES `Users` (`Id`) ON DELETE RESTRICT,
    CONSTRAINT `CK_RoomUtilityBills_Period` CHECK (`PeriodMonth` BETWEEN 1 AND 12 AND `PeriodYear` BETWEEN 2000 AND 2999),
    CONSTRAINT `CK_RoomUtilityBills_Indexes` CHECK (`CurrentElectricityIndex` >= `PreviousElectricityIndex` AND `PreviousElectricityIndex` >= 0),
    CONSTRAINT `CK_RoomUtilityBills_Prices` CHECK (`ElectricityUnitPrice` >= 0 AND `WaterUnitPrice` >= 0),
    CONSTRAINT `CK_RoomUtilityBills_TenantCount` CHECK (`TenantCount` >= 0),
    CONSTRAINT `CK_RoomUtilityBills_Amounts` CHECK (
        `ElectricityAmount` >= 0 AND `WaterAmount` >= 0 AND `TotalAmount` >= 0
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE INDEX `IX_RoomUtilityBills_RoomId` ON `RoomUtilityBills` (`RoomId`);
CREATE INDEX `IX_RoomUtilityBills_OwnerId` ON `RoomUtilityBills` (`OwnerId`);
CREATE INDEX `IX_RoomUtilityBills_Period` ON `RoomUtilityBills` (`PeriodYear`, `PeriodMonth`);
