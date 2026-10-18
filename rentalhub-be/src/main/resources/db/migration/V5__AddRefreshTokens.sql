CREATE TABLE `RefreshTokens` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `AccountId` BIGINT UNSIGNED NOT NULL,
    `TokenHash` BINARY(32) NOT NULL,
    `ExpiresAt` DATETIME(6) NOT NULL,
    `RevokedAt` DATETIME(6) NULL,
    `CreatedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT `PK_RefreshTokens` PRIMARY KEY (`Id`),
    CONSTRAINT `UQ_RefreshTokens_TokenHash` UNIQUE (`TokenHash`),
    CONSTRAINT `FK_RefreshTokens_Accounts_AccountId` FOREIGN KEY (`AccountId`) REFERENCES `Accounts` (`Id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE INDEX `IX_RefreshTokens_ExpiresAt` ON `RefreshTokens` (`ExpiresAt`);
