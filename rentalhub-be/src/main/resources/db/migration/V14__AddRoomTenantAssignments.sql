-- Tính năng gán người thuê trực tiếp (Tenant Assignment):
-- chủ trọ nhập thông tin người thuê không có tài khoản trên hệ thống.
-- Một phòng chỉ được có một bản ghi đang hiệu lực (ACTIVE);
-- bản ghi ENDED giữ lại làm lịch sử thuê của phòng.
CREATE TABLE `RoomTenantAssignments` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `RoomId` BIGINT UNSIGNED NOT NULL,
    `OwnerId` BIGINT UNSIGNED NOT NULL COMMENT 'Owner snapshot for authorization and history',
    `FullName` VARCHAR(150) NOT NULL,
    `Phone` VARCHAR(30) NOT NULL,
    `Email` VARCHAR(254) NULL,
    `Note` VARCHAR(500) NULL,
    `StartDate` DATETIME(6) NULL,
    `MonthlyPrice` DECIMAL(18, 2) NULL,
    `Deposit` DECIMAL(18, 2) NULL,
    `PaymentDueDay` TINYINT UNSIGNED NULL,
    `Status` VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    `ActiveRoomId` BIGINT UNSIGNED GENERATED ALWAYS AS (CASE WHEN `Status` = 'ACTIVE' THEN `RoomId` ELSE NULL END) STORED,
    `EndedAt` DATETIME(6) NULL,
    `CreatedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    `UpdatedAt` DATETIME(6) NULL,
    CONSTRAINT `PK_RoomTenantAssignments` PRIMARY KEY (`Id`),
    CONSTRAINT `UQ_RoomTenantAssignments_ActiveRoomId` UNIQUE (`ActiveRoomId`),
    CONSTRAINT `FK_RoomTenantAssignments_Rooms_RoomId` FOREIGN KEY (`RoomId`) REFERENCES `Rooms` (`Id`) ON DELETE RESTRICT,
    CONSTRAINT `FK_RoomTenantAssignments_Users_OwnerId` FOREIGN KEY (`OwnerId`) REFERENCES `Users` (`Id`) ON DELETE RESTRICT,
    CONSTRAINT `CK_RoomTenantAssignments_MonthlyPrice` CHECK (`MonthlyPrice` IS NULL OR `MonthlyPrice` >= 0),
    CONSTRAINT `CK_RoomTenantAssignments_Deposit` CHECK (`Deposit` IS NULL OR `Deposit` >= 0),
    CONSTRAINT `CK_RoomTenantAssignments_PaymentDueDay` CHECK (`PaymentDueDay` IS NULL OR `PaymentDueDay` BETWEEN 1 AND 31),
    CONSTRAINT `CK_RoomTenantAssignments_Status` CHECK (`Status` IN ('ACTIVE', 'ENDED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE INDEX `IX_RoomTenantAssignments_RoomId` ON `RoomTenantAssignments` (`RoomId`);
CREATE INDEX `IX_RoomTenantAssignments_OwnerId` ON `RoomTenantAssignments` (`OwnerId`);
