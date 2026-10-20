ALTER TABLE `Accounts`
    ADD COLUMN `DeletionRequestedAt` DATETIME(6) NULL,
    ADD COLUMN `DeletionScheduledAt` DATETIME(6) NULL;

ALTER TABLE `Accounts`
    DROP CHECK `CK_Accounts_Status`;

ALTER TABLE `Accounts`
    ADD CONSTRAINT `CK_Accounts_Status`
    CHECK (`Status` IN ('ACTIVE', 'INACTIVE', 'LOCKED', 'PENDING_DELETION'));

CREATE INDEX `IX_Accounts_Status_DeletionScheduledAt`
    ON `Accounts` (`Status`, `DeletionScheduledAt`);
