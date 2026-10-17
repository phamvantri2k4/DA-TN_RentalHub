CREATE TABLE `EmailVerificationOtps` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `AccountId` BIGINT UNSIGNED NOT NULL,
    `OtpKeyHash` BINARY(32) NOT NULL,
    `ExpiresAt` DATETIME(6) NOT NULL,
    `AttemptCount` TINYINT UNSIGNED NOT NULL DEFAULT 0,
    `ResendCount` TINYINT UNSIGNED NOT NULL DEFAULT 0,
    `LastSentAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    `CreatedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT `PK_EmailVerificationOtps` PRIMARY KEY (`Id`),
    CONSTRAINT `UQ_EmailVerificationOtps_AccountId` UNIQUE (`AccountId`),
    CONSTRAINT `UQ_EmailVerificationOtps_OtpKeyHash` UNIQUE (`OtpKeyHash`),
    CONSTRAINT `FK_EmailVerificationOtps_Accounts_AccountId`
        FOREIGN KEY (`AccountId`) REFERENCES `Accounts` (`Id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
