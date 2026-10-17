CREATE TABLE `LoginOtpTokens` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `Purpose` VARCHAR(32) NOT NULL,
    `Target` VARCHAR(254) NOT NULL,
    `Payload` JSON NOT NULL,
    `OtpKeyHash` BINARY(32) NOT NULL,
    `TempToken` CHAR(36) NOT NULL,
    `ExpiresAt` DATETIME(6) NOT NULL,
    `AttemptCount` TINYINT UNSIGNED NOT NULL DEFAULT 0,
    `CreatedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT `PK_LoginOtpTokens` PRIMARY KEY (`Id`),
    CONSTRAINT `UQ_LoginOtpTokens_OtpKeyHash` UNIQUE (`OtpKeyHash`),
    CONSTRAINT `UQ_LoginOtpTokens_TempToken` UNIQUE (`TempToken`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

DROP TABLE IF EXISTS `RegistrationOtpChallenges`;
DROP TABLE IF EXISTS `EmailVerificationOtps`;

ALTER TABLE `Accounts`
    DROP CHECK `CK_Accounts_Status`;

ALTER TABLE `Accounts`
    ADD CONSTRAINT `CK_Accounts_Status`
    CHECK (`Status` IN ('ACTIVE', 'INACTIVE', 'LOCKED'));
