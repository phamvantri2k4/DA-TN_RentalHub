ALTER TABLE `Users`
    ADD COLUMN `EmailVerifiedAt` DATETIME(6) NULL;

UPDATE `Users`
SET `EmailVerifiedAt` = `CreatedAt`;
