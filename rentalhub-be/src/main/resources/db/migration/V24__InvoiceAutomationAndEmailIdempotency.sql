-- FEAT-invoice-management: tự động hóa hóa đơn tháng và chống trùng email.
-- Bổ sung trạng thái chờ điện nước + các cột tiền nullable cho hóa đơn chốt
-- tại thời điểm tạo; log email có trạng thái/retry + unique theo hợp đồng/kỳ;
-- cờ xác nhận kỳ không phát sinh điện nước. Không sửa V1/V22/V23.

ALTER TABLE `UtilityBills`
    MODIFY COLUMN `IssuedAt` DATETIME(6) NULL DEFAULT NULL,
    MODIFY COLUMN `ElectricityAmount` DECIMAL(18, 2) NULL DEFAULT NULL,
    MODIFY COLUMN `WaterAmount` DECIMAL(18, 2) NULL DEFAULT NULL,
    MODIFY COLUMN `TotalAmount` DECIMAL(18, 2) NULL DEFAULT NULL,
    DROP CHECK `CK_UtilityBills_Status`,
    ADD CONSTRAINT `CK_UtilityBills_Status`
        CHECK (`Status` IN ('PENDING_UTILITY', 'UNPAID', 'PAID', 'OVERDUE', 'CANCELLED')),
    ADD CONSTRAINT `CK_UtilityBills_UtilityAmounts` CHECK (
        (`Status` = 'PENDING_UTILITY'
            AND `ElectricityAmount` IS NULL
            AND `WaterAmount` IS NULL
            AND `TotalAmount` IS NULL
            AND `IssuedAt` IS NULL)
        OR (`Status` <> 'PENDING_UTILITY'
            AND `ElectricityAmount` IS NOT NULL
            AND `WaterAmount` IS NOT NULL
            AND `TotalAmount` IS NOT NULL
            AND `IssuedAt` IS NOT NULL)
    ),
    ADD CONSTRAINT `CK_UtilityBills_TotalAmount` CHECK (
        `TotalAmount` IS NULL
        OR `TotalAmount` = `RentAmount` + `ElectricityAmount` + `WaterAmount`
    );

ALTER TABLE `PaymentReminderEmailLogs`
    MODIFY COLUMN `SentAt` DATETIME(6) NULL DEFAULT NULL,
    ADD COLUMN `EmailStatus` VARCHAR(20) NOT NULL DEFAULT 'PENDING' AFTER `EmailType`,
    ADD COLUMN `AttemptCount` INT UNSIGNED NOT NULL DEFAULT 0 AFTER `EmailStatus`,
    ADD COLUMN `LastAttemptAt` DATETIME(6) NULL AFTER `AttemptCount`,
    ADD COLUMN `FailureReason` VARCHAR(500) NULL AFTER `LastAttemptAt`;

-- Log cũ đã gửi: đánh dấu SENT để không bị coi là chưa gửi.
UPDATE `PaymentReminderEmailLogs`
SET `EmailStatus` = 'SENT',
    `AttemptCount` = 1,
    `LastAttemptAt` = `SentAt`
WHERE `SentAt` IS NOT NULL;

-- Giữ bản ghi Id nhỏ nhất trước khi thêm unique key.
DELETE duplicate_log FROM `PaymentReminderEmailLogs` duplicate_log
JOIN `PaymentReminderEmailLogs` kept_log
  ON duplicate_log.`RentalContractId` = kept_log.`RentalContractId`
 AND duplicate_log.`BillingYear` = kept_log.`BillingYear`
 AND duplicate_log.`BillingMonth` = kept_log.`BillingMonth`
 AND duplicate_log.`EmailType` = kept_log.`EmailType`
 AND duplicate_log.`Id` > kept_log.`Id`;

ALTER TABLE `PaymentReminderEmailLogs`
    ADD CONSTRAINT `UQ_PaymentReminderEmailLogs_Contract_Period_Type`
        UNIQUE (`RentalContractId`, `BillingYear`, `BillingMonth`, `EmailType`),
    ADD CONSTRAINT `CK_PaymentReminderEmailLogs_EmailStatus`
        CHECK (`EmailStatus` IN ('PENDING', 'SENDING', 'SENT', 'FAILED', 'SKIPPED')),
    ADD CONSTRAINT `CK_PaymentReminderEmailLogs_SentAt`
        CHECK ((`EmailStatus` = 'SENT' AND `SentAt` IS NOT NULL)
            OR (`EmailStatus` <> 'SENT' AND `SentAt` IS NULL)),
    ADD INDEX `IX_PaymentReminderEmailLogs_Status_DueDate` (`EmailStatus`, `DueDate`);

ALTER TABLE `RoomUtilityBills`
    ADD COLUMN `NoChargeConfirmed` TINYINT(1) NOT NULL DEFAULT 0 AFTER `TotalAmount`,
    ADD CONSTRAINT `CK_RoomUtilityBills_NoCharge` CHECK (
        `NoChargeConfirmed` = 0 OR `TotalAmount` = 0
    );
