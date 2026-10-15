-- RentalHub initial schema for MySQL 8.0.16+ and Flyway.
-- The RentalHub database itself is created by Connector/J (see application.properties).
-- All entity and column names use PascalCase. Foreign keys stay inside this database.

ALTER DATABASE `RentalHub` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

CREATE TABLE `Accounts` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `Username` VARCHAR(100) NOT NULL,
    `PasswordHash` VARCHAR(255) NOT NULL,
    `Role` VARCHAR(20) NOT NULL,
    `Status` VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    `CreatedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    `UpdatedAt` DATETIME(6) NULL,
    CONSTRAINT `PK_Accounts` PRIMARY KEY (`Id`),
    CONSTRAINT `UQ_Accounts_Username` UNIQUE (`Username`),
    CONSTRAINT `CK_Accounts_Role` CHECK (`Role` IN ('ADMIN', 'OWNER', 'RENTER')),
    CONSTRAINT `CK_Accounts_Status` CHECK (`Status` IN ('ACTIVE', 'INACTIVE', 'LOCKED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `Users` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `AccountId` BIGINT UNSIGNED NOT NULL,
    `FullName` VARCHAR(150) NOT NULL,
    `Email` VARCHAR(254) NOT NULL,
    `Phone` VARCHAR(30) NULL,
    `Address` VARCHAR(500) NULL,
    `AvatarUrl` VARCHAR(2048) NULL,
    `CreatedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    `UpdatedAt` DATETIME(6) NULL,
    CONSTRAINT `PK_Users` PRIMARY KEY (`Id`),
    CONSTRAINT `UQ_Users_AccountId` UNIQUE (`AccountId`),
    CONSTRAINT `UQ_Users_Email` UNIQUE (`Email`),
    CONSTRAINT `UQ_Users_Phone` UNIQUE (`Phone`),
    CONSTRAINT `FK_Users_Accounts_AccountId` FOREIGN KEY (`AccountId`) REFERENCES `Accounts` (`Id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `UserBankAccounts` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `UserId` BIGINT UNSIGNED NOT NULL,
    `BankId` VARCHAR(50) NOT NULL,
    `BankName` VARCHAR(150) NULL,
    `BankAccountNo` VARCHAR(50) NOT NULL,
    `BankAccountName` VARCHAR(150) NULL,
    `IsDefault` TINYINT(1) NOT NULL DEFAULT 0,
    `DefaultUserId` BIGINT UNSIGNED GENERATED ALWAYS AS (CASE WHEN `IsDefault` = 1 THEN `UserId` ELSE NULL END) STORED,
    `CreatedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    `UpdatedAt` DATETIME(6) NULL,
    CONSTRAINT `PK_UserBankAccounts` PRIMARY KEY (`Id`),
    CONSTRAINT `UQ_UserBankAccounts_User_BankAccount` UNIQUE (`UserId`, `BankId`, `BankAccountNo`),
    CONSTRAINT `UQ_UserBankAccounts_DefaultPerUser` UNIQUE (`DefaultUserId`),
    CONSTRAINT `FK_UserBankAccounts_Users_UserId` FOREIGN KEY (`UserId`) REFERENCES `Users` (`Id`) ON DELETE RESTRICT,
    CONSTRAINT `CK_UserBankAccounts_IsDefault` CHECK (`IsDefault` IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `Hostels` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `OwnerId` BIGINT UNSIGNED NOT NULL,
    `Name` VARCHAR(150) NOT NULL,
    `Address` VARCHAR(500) NOT NULL,
    `Ward` VARCHAR(100) NULL,
    `District` VARCHAR(100) NULL,
    `Province` VARCHAR(100) NOT NULL,
    `Latitude` DECIMAL(10, 7) NULL,
    `Longitude` DECIMAL(10, 7) NULL,
    `Description` TEXT NULL,
    `Status` VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    `CreatedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    `UpdatedAt` DATETIME(6) NULL,
    CONSTRAINT `PK_Hostels` PRIMARY KEY (`Id`),
    CONSTRAINT `FK_Hostels_Users_OwnerId` FOREIGN KEY (`OwnerId`) REFERENCES `Users` (`Id`) ON DELETE RESTRICT,
    CONSTRAINT `CK_Hostels_Status` CHECK (`Status` IN ('ACTIVE', 'INACTIVE', 'SUSPENDED')),
    CONSTRAINT `CK_Hostels_Latitude` CHECK (`Latitude` IS NULL OR `Latitude` BETWEEN -90 AND 90),
    CONSTRAINT `CK_Hostels_Longitude` CHECK (`Longitude` IS NULL OR `Longitude` BETWEEN -180 AND 180)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `Rooms` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `HostelId` BIGINT UNSIGNED NOT NULL,
    `RoomNumber` VARCHAR(50) NOT NULL,
    `Title` VARCHAR(200) NOT NULL,
    `Description` TEXT NULL,
    `Price` DECIMAL(18, 2) NOT NULL,
    `Deposit` DECIMAL(18, 2) NOT NULL DEFAULT 0,
    `Area` DECIMAL(8, 2) NULL,
    `Status` VARCHAR(20) NOT NULL DEFAULT 'AVAILABLE',
    `CreatedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    `UpdatedAt` DATETIME(6) NULL,
    CONSTRAINT `PK_Rooms` PRIMARY KEY (`Id`),
    CONSTRAINT `UQ_Rooms_Hostel_RoomNumber` UNIQUE (`HostelId`, `RoomNumber`),
    CONSTRAINT `FK_Rooms_Hostels_HostelId` FOREIGN KEY (`HostelId`) REFERENCES `Hostels` (`Id`) ON DELETE RESTRICT,
    CONSTRAINT `CK_Rooms_Price` CHECK (`Price` >= 0),
    CONSTRAINT `CK_Rooms_Deposit` CHECK (`Deposit` >= 0),
    CONSTRAINT `CK_Rooms_Area` CHECK (`Area` IS NULL OR `Area` > 0),
    CONSTRAINT `CK_Rooms_Status` CHECK (`Status` IN ('AVAILABLE', 'RENTED', 'UNAVAILABLE'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `Amenities` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `Code` VARCHAR(50) NOT NULL,
    `Name` VARCHAR(150) NOT NULL,
    `Category` VARCHAR(80) NULL,
    `IsActive` TINYINT(1) NOT NULL DEFAULT 1,
    CONSTRAINT `PK_Amenities` PRIMARY KEY (`Id`),
    CONSTRAINT `UQ_Amenities_Code` UNIQUE (`Code`),
    CONSTRAINT `UQ_Amenities_Name` UNIQUE (`Name`),
    CONSTRAINT `CK_Amenities_IsActive` CHECK (`IsActive` IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `RoomAmenities` (
    `RoomId` BIGINT UNSIGNED NOT NULL,
    `AmenityId` BIGINT UNSIGNED NOT NULL,
    `Note` VARCHAR(255) NULL,
    CONSTRAINT `PK_RoomAmenities` PRIMARY KEY (`RoomId`, `AmenityId`),
    CONSTRAINT `FK_RoomAmenities_Rooms_RoomId` FOREIGN KEY (`RoomId`) REFERENCES `Rooms` (`Id`) ON DELETE CASCADE,
    CONSTRAINT `FK_RoomAmenities_Amenities_AmenityId` FOREIGN KEY (`AmenityId`) REFERENCES `Amenities` (`Id`) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `Posts` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `RoomId` BIGINT UNSIGNED NOT NULL,
    `Title` VARCHAR(200) NOT NULL,
    `Description` TEXT NOT NULL,
    `Status` VARCHAR(25) NOT NULL DEFAULT 'DRAFT',
    `ActiveRoomId` BIGINT UNSIGNED GENERATED ALWAYS AS (CASE WHEN `Status` IN ('PENDING_REVIEW', 'PUBLISHED', 'RENTED') THEN `RoomId` ELSE NULL END) STORED,
    `CreatedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    `UpdatedAt` DATETIME(6) NULL,
    CONSTRAINT `PK_Posts` PRIMARY KEY (`Id`),
    CONSTRAINT `UQ_Posts_OneActivePostPerRoom` UNIQUE (`ActiveRoomId`),
    CONSTRAINT `FK_Posts_Rooms_RoomId` FOREIGN KEY (`RoomId`) REFERENCES `Rooms` (`Id`) ON DELETE RESTRICT,
    CONSTRAINT `CK_Posts_Status` CHECK (`Status` IN ('DRAFT', 'PENDING_REVIEW', 'PUBLISHED', 'RENTED', 'HIDDEN', 'REJECTED', 'ARCHIVED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `PostImages` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `PostId` BIGINT UNSIGNED NOT NULL,
    `ImageUrl` VARCHAR(2048) NOT NULL,
    `SortOrder` SMALLINT UNSIGNED NOT NULL DEFAULT 0,
    `CreatedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT `PK_PostImages` PRIMARY KEY (`Id`),
    CONSTRAINT `UQ_PostImages_Post_SortOrder` UNIQUE (`PostId`, `SortOrder`),
    CONSTRAINT `FK_PostImages_Posts_PostId` FOREIGN KEY (`PostId`) REFERENCES `Posts` (`Id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `RentalRequests` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `RoomId` BIGINT UNSIGNED NOT NULL,
    `RenterId` BIGINT UNSIGNED NOT NULL,
    `RequestType` VARCHAR(30) NOT NULL DEFAULT 'RENT',
    `Status` VARCHAR(25) NOT NULL DEFAULT 'PENDING',
    `Note` TEXT NULL,
    `SentAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    `UpdatedAt` DATETIME(6) NULL,
    CONSTRAINT `PK_RentalRequests` PRIMARY KEY (`Id`),
    CONSTRAINT `UQ_RentalRequests_Id_Room_Renter` UNIQUE (`Id`, `RoomId`, `RenterId`),
    CONSTRAINT `FK_RentalRequests_Rooms_RoomId` FOREIGN KEY (`RoomId`) REFERENCES `Rooms` (`Id`) ON DELETE RESTRICT,
    CONSTRAINT `FK_RentalRequests_Users_RenterId` FOREIGN KEY (`RenterId`) REFERENCES `Users` (`Id`) ON DELETE RESTRICT,
    CONSTRAINT `CK_RentalRequests_Type` CHECK (`RequestType` IN ('RENT', 'VIEWING')),
    CONSTRAINT `CK_RentalRequests_Status` CHECK (`Status` IN ('PENDING', 'ACCEPTED', 'REJECTED', 'CANCELLED', 'WITHDRAWN'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `RentalContracts` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `RentalRequestId` BIGINT UNSIGNED NOT NULL,
    `RoomId` BIGINT UNSIGNED NOT NULL,
    `OwnerId` BIGINT UNSIGNED NOT NULL COMMENT 'Owner party snapshot for contract and review history',
    `RenterId` BIGINT UNSIGNED NOT NULL COMMENT 'Renter party snapshot for contract and review history',
    `StartDate` DATETIME(6) NOT NULL,
    `EndDate` DATETIME(6) NULL,
    `MonthlyPrice` DECIMAL(18, 2) NOT NULL,
    `Deposit` DECIMAL(18, 2) NOT NULL DEFAULT 0,
    `PaymentDueDay` TINYINT UNSIGNED NULL,
    `Terms` TEXT NOT NULL,
    `Status` VARCHAR(25) NOT NULL DEFAULT 'DRAFT',
    `ActiveRoomId` BIGINT UNSIGNED GENERATED ALWAYS AS (CASE WHEN `Status` = 'ACTIVE' THEN `RoomId` ELSE NULL END) STORED,
    `CreatedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    `UpdatedAt` DATETIME(6) NULL,
    CONSTRAINT `PK_RentalContracts` PRIMARY KEY (`Id`),
    CONSTRAINT `UQ_RentalContracts_RentalRequestId` UNIQUE (`RentalRequestId`),
    CONSTRAINT `UQ_RentalContracts_ActiveRoomId` UNIQUE (`ActiveRoomId`),
    CONSTRAINT `FK_RentalContracts_RentalRequests_Request_Room_Renter` FOREIGN KEY (`RentalRequestId`, `RoomId`, `RenterId`) REFERENCES `RentalRequests` (`Id`, `RoomId`, `RenterId`) ON DELETE RESTRICT,
    CONSTRAINT `FK_RentalContracts_Rooms_RoomId` FOREIGN KEY (`RoomId`) REFERENCES `Rooms` (`Id`) ON DELETE RESTRICT,
    CONSTRAINT `FK_RentalContracts_Users_OwnerId` FOREIGN KEY (`OwnerId`) REFERENCES `Users` (`Id`) ON DELETE RESTRICT,
    CONSTRAINT `FK_RentalContracts_Users_RenterId` FOREIGN KEY (`RenterId`) REFERENCES `Users` (`Id`) ON DELETE RESTRICT,
    CONSTRAINT `CK_RentalContracts_MonthlyPrice` CHECK (`MonthlyPrice` >= 0),
    CONSTRAINT `CK_RentalContracts_Deposit` CHECK (`Deposit` >= 0),
    CONSTRAINT `CK_RentalContracts_PaymentDueDay` CHECK (`PaymentDueDay` IS NULL OR `PaymentDueDay` BETWEEN 1 AND 31),
    CONSTRAINT `CK_RentalContracts_Dates` CHECK (`EndDate` IS NULL OR `EndDate` >= `StartDate`),
    CONSTRAINT `CK_RentalContracts_CompletedRequiresEndDate` CHECK (`Status` <> 'COMPLETED' OR `EndDate` IS NOT NULL),
    CONSTRAINT `CK_RentalContracts_Status` CHECK (`Status` IN ('DRAFT', 'PENDING_SIGNATURE', 'ACTIVE', 'COMPLETED', 'CANCELLED', 'TERMINATED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `ContractSignatures` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `RentalContractId` BIGINT UNSIGNED NOT NULL,
    `SignerUserId` BIGINT UNSIGNED NOT NULL,
    `SignerRole` VARCHAR(20) NOT NULL,
    `SignatureMethod` VARCHAR(30) NOT NULL,
    `SignatureImageUrl` VARCHAR(2048) NULL,
    `DocumentHash` VARCHAR(128) NULL,
    `VerificationReference` VARCHAR(191) NULL,
    `SignedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT `PK_ContractSignatures` PRIMARY KEY (`Id`),
    CONSTRAINT `UQ_ContractSignatures_Contract_Signer` UNIQUE (`RentalContractId`, `SignerUserId`),
    CONSTRAINT `UQ_ContractSignatures_Contract_Role` UNIQUE (`RentalContractId`, `SignerRole`),
    CONSTRAINT `FK_ContractSignatures_RentalContracts_ContractId` FOREIGN KEY (`RentalContractId`) REFERENCES `RentalContracts` (`Id`) ON DELETE CASCADE,
    CONSTRAINT `FK_ContractSignatures_Users_SignerId` FOREIGN KEY (`SignerUserId`) REFERENCES `Users` (`Id`) ON DELETE RESTRICT,
    CONSTRAINT `CK_ContractSignatures_Role` CHECK (`SignerRole` IN ('OWNER', 'RENTER')),
    CONSTRAINT `CK_ContractSignatures_Method` CHECK (`SignatureMethod` IN ('OTP', 'DRAWN', 'PROVIDER'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `RentalContractHistories` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `RentalContractId` BIGINT UNSIGNED NOT NULL,
    `ChangedByUserId` BIGINT UNSIGNED NULL,
    `Action` VARCHAR(50) NOT NULL,
    `OldStatus` VARCHAR(25) NULL,
    `NewStatus` VARCHAR(25) NULL,
    `DetailsJson` JSON NULL,
    `CreatedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT `PK_RentalContractHistories` PRIMARY KEY (`Id`),
    CONSTRAINT `FK_RentalContractHistories_Contracts_ContractId` FOREIGN KEY (`RentalContractId`) REFERENCES `RentalContracts` (`Id`) ON DELETE CASCADE,
    CONSTRAINT `FK_RentalContractHistories_Users_ChangedByUserId` FOREIGN KEY (`ChangedByUserId`) REFERENCES `Users` (`Id`) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `RentalPayments` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `RentalContractId` BIGINT UNSIGNED NOT NULL,
    `BillingMonth` TINYINT UNSIGNED NOT NULL,
    `BillingYear` SMALLINT UNSIGNED NOT NULL,
    `Amount` DECIMAL(18, 2) NOT NULL,
    `DueDate` DATETIME(6) NOT NULL,
    `PaidAt` DATETIME(6) NULL,
    `Status` VARCHAR(20) NOT NULL DEFAULT 'UNPAID',
    `CreatedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    `UpdatedAt` DATETIME(6) NULL,
    CONSTRAINT `PK_RentalPayments` PRIMARY KEY (`Id`),
    CONSTRAINT `UQ_RentalPayments_Contract_Period` UNIQUE (`RentalContractId`, `BillingYear`, `BillingMonth`),
    CONSTRAINT `FK_RentalPayments_RentalContracts_ContractId` FOREIGN KEY (`RentalContractId`) REFERENCES `RentalContracts` (`Id`) ON DELETE RESTRICT,
    CONSTRAINT `CK_RentalPayments_BillingMonth` CHECK (`BillingMonth` BETWEEN 1 AND 12),
    CONSTRAINT `CK_RentalPayments_BillingYear` CHECK (`BillingYear` BETWEEN 2000 AND 2200),
    CONSTRAINT `CK_RentalPayments_Amount` CHECK (`Amount` >= 0),
    CONSTRAINT `CK_RentalPayments_Status` CHECK (`Status` IN ('UNPAID', 'PAID', 'OVERDUE', 'CANCELLED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `PaymentReminderEmailLogs` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `RentalContractId` BIGINT UNSIGNED NOT NULL,
    `BillingMonth` TINYINT UNSIGNED NOT NULL,
    `BillingYear` SMALLINT UNSIGNED NOT NULL,
    `RecipientEmail` VARCHAR(254) NOT NULL,
    `EmailType` VARCHAR(30) NOT NULL,
    `DueDate` DATETIME(6) NOT NULL,
    `SentAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT `PK_PaymentReminderEmailLogs` PRIMARY KEY (`Id`),
    CONSTRAINT `FK_PaymentReminderEmailLogs_Contracts_ContractId` FOREIGN KEY (`RentalContractId`) REFERENCES `RentalContracts` (`Id`) ON DELETE CASCADE,
    CONSTRAINT `CK_PaymentReminderEmailLogs_BillingMonth` CHECK (`BillingMonth` BETWEEN 1 AND 12),
    CONSTRAINT `CK_PaymentReminderEmailLogs_BillingYear` CHECK (`BillingYear` BETWEEN 2000 AND 2200)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `PaymentProofs` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `RentalPaymentId` BIGINT UNSIGNED NOT NULL,
    `SubmittedByUserId` BIGINT UNSIGNED NOT NULL,
    `ImageUrl` VARCHAR(2048) NOT NULL,
    `Note` TEXT NULL,
    `Status` VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    `ReviewNote` TEXT NULL,
    `SubmittedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    `ReviewedAt` DATETIME(6) NULL,
    CONSTRAINT `PK_PaymentProofs` PRIMARY KEY (`Id`),
    CONSTRAINT `FK_PaymentProofs_RentalPayments_PaymentId` FOREIGN KEY (`RentalPaymentId`) REFERENCES `RentalPayments` (`Id`) ON DELETE CASCADE,
    CONSTRAINT `FK_PaymentProofs_Users_SubmittedByUserId` FOREIGN KEY (`SubmittedByUserId`) REFERENCES `Users` (`Id`) ON DELETE RESTRICT,
    CONSTRAINT `CK_PaymentProofs_Status` CHECK (`Status` IN ('PENDING', 'APPROVED', 'REJECTED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `VnPayTransactions` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `RentalPaymentId` BIGINT UNSIGNED NOT NULL,
    `UserId` BIGINT UNSIGNED NOT NULL,
    `TxnRef` VARCHAR(100) NOT NULL,
    `Amount` BIGINT UNSIGNED NOT NULL COMMENT 'VNPay amount in the provider smallest unit',
    `OrderInfo` VARCHAR(500) NOT NULL,
    `VnPayResponseCode` VARCHAR(20) NULL,
    `VnPayTransactionId` VARCHAR(100) NULL,
    `VnPayBankCode` VARCHAR(50) NULL,
    `VnPaySecureHash` VARCHAR(256) NULL,
    `Status` VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    `CreatedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    `CompletedAt` DATETIME(6) NULL,
    CONSTRAINT `PK_VnPayTransactions` PRIMARY KEY (`Id`),
    CONSTRAINT `UQ_VnPayTransactions_TxnRef` UNIQUE (`TxnRef`),
    CONSTRAINT `FK_VnPayTransactions_RentalPayments_PaymentId` FOREIGN KEY (`RentalPaymentId`) REFERENCES `RentalPayments` (`Id`) ON DELETE RESTRICT,
    CONSTRAINT `FK_VnPayTransactions_Users_UserId` FOREIGN KEY (`UserId`) REFERENCES `Users` (`Id`) ON DELETE RESTRICT,
    CONSTRAINT `CK_VnPayTransactions_Amount` CHECK (`Amount` > 0),
    CONSTRAINT `CK_VnPayTransactions_Status` CHECK (`Status` IN ('PENDING', 'SUCCESS', 'FAILED', 'CANCELLED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `ChatConversations` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `PostId` BIGINT UNSIGNED NOT NULL,
    `RenterId` BIGINT UNSIGNED NOT NULL,
    `CreatedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    `UpdatedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    `OwnerLastReadAt` DATETIME(6) NULL,
    `RenterLastReadAt` DATETIME(6) NULL,
    CONSTRAINT `PK_ChatConversations` PRIMARY KEY (`Id`),
    CONSTRAINT `UQ_ChatConversations_Post_Renter` UNIQUE (`PostId`, `RenterId`),
    CONSTRAINT `FK_ChatConversations_Posts_PostId` FOREIGN KEY (`PostId`) REFERENCES `Posts` (`Id`) ON DELETE CASCADE,
    CONSTRAINT `FK_ChatConversations_Users_RenterId` FOREIGN KEY (`RenterId`) REFERENCES `Users` (`Id`) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `ChatMessages` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `ConversationId` BIGINT UNSIGNED NOT NULL,
    `SenderId` BIGINT UNSIGNED NOT NULL,
    `Content` TEXT NOT NULL,
    `SentAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT `PK_ChatMessages` PRIMARY KEY (`Id`),
    CONSTRAINT `FK_ChatMessages_ChatConversations_ConversationId` FOREIGN KEY (`ConversationId`) REFERENCES `ChatConversations` (`Id`) ON DELETE CASCADE,
    CONSTRAINT `FK_ChatMessages_Users_SenderId` FOREIGN KEY (`SenderId`) REFERENCES `Users` (`Id`) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `Reviews` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `RentalContractId` BIGINT UNSIGNED NOT NULL,
    `ReviewerUserId` BIGINT UNSIGNED NOT NULL,
    `Rating` TINYINT UNSIGNED NOT NULL,
    `OwnerRating` TINYINT UNSIGNED NULL,
    `Comment` TEXT NULL,
    `CreatedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    `UpdatedAt` DATETIME(6) NULL,
    CONSTRAINT `PK_Reviews` PRIMARY KEY (`Id`),
    CONSTRAINT `UQ_Reviews_RentalContractId` UNIQUE (`RentalContractId`),
    CONSTRAINT `FK_Reviews_RentalContracts_ContractId` FOREIGN KEY (`RentalContractId`) REFERENCES `RentalContracts` (`Id`) ON DELETE RESTRICT,
    CONSTRAINT `FK_Reviews_Users_ReviewerUserId` FOREIGN KEY (`ReviewerUserId`) REFERENCES `Users` (`Id`) ON DELETE RESTRICT,
    CONSTRAINT `CK_Reviews_Rating` CHECK (`Rating` BETWEEN 1 AND 5),
    CONSTRAINT `CK_Reviews_OwnerRating` CHECK (`OwnerRating` IS NULL OR `OwnerRating` BETWEEN 1 AND 5)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `RoomReviewSummaries` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `RoomId` BIGINT UNSIGNED NOT NULL,
    `SummaryText` TEXT NOT NULL,
    `PositiveHighlights` JSON NULL,
    `NegativeHighlights` JSON NULL,
    `ModelName` VARCHAR(191) NULL,
    `PromptVersion` VARCHAR(50) NULL,
    `SourceReviewsUpdatedAt` DATETIME(6) NULL,
    `GeneratedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT `PK_RoomReviewSummaries` PRIMARY KEY (`Id`),
    CONSTRAINT `UQ_RoomReviewSummaries_RoomId` UNIQUE (`RoomId`),
    CONSTRAINT `FK_RoomReviewSummaries_Rooms_RoomId` FOREIGN KEY (`RoomId`) REFERENCES `Rooms` (`Id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `Notifications` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `UserId` BIGINT UNSIGNED NOT NULL,
    `Type` VARCHAR(50) NOT NULL,
    `Message` VARCHAR(1000) NOT NULL,
    `RelatedType` VARCHAR(50) NULL,
    `RelatedId` BIGINT UNSIGNED NULL,
    `IsRead` TINYINT(1) NOT NULL DEFAULT 0,
    `CreatedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT `PK_Notifications` PRIMARY KEY (`Id`),
    CONSTRAINT `FK_Notifications_Users_UserId` FOREIGN KEY (`UserId`) REFERENCES `Users` (`Id`) ON DELETE CASCADE,
    CONSTRAINT `CK_Notifications_IsRead` CHECK (`IsRead` IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `UtilityTypes` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `Code` VARCHAR(30) NOT NULL,
    `Name` VARCHAR(100) NOT NULL,
    `Unit` VARCHAR(30) NOT NULL,
    `IsActive` TINYINT(1) NOT NULL DEFAULT 1,
    `CreatedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT `PK_UtilityTypes` PRIMARY KEY (`Id`),
    CONSTRAINT `UQ_UtilityTypes_Code` UNIQUE (`Code`),
    CONSTRAINT `CK_UtilityTypes_IsActive` CHECK (`IsActive` IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `RoomUtilitySettings` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `RoomId` BIGINT UNSIGNED NOT NULL,
    `UtilityTypeId` BIGINT UNSIGNED NOT NULL,
    `BillingMethod` VARCHAR(20) NOT NULL,
    `UnitPrice` DECIMAL(18, 2) NULL,
    `FixedMonthlyAmount` DECIMAL(18, 2) NULL,
    `EffectiveFrom` DATE NOT NULL,
    `EffectiveTo` DATE NULL,
    `CreatedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT `PK_RoomUtilitySettings` PRIMARY KEY (`Id`),
    CONSTRAINT `UQ_RoomUtilitySettings_Room_Utility_EffectiveFrom` UNIQUE (`RoomId`, `UtilityTypeId`, `EffectiveFrom`),
    CONSTRAINT `FK_RoomUtilitySettings_Rooms_RoomId` FOREIGN KEY (`RoomId`) REFERENCES `Rooms` (`Id`) ON DELETE CASCADE,
    CONSTRAINT `FK_RoomUtilitySettings_UtilityTypes_UtilityTypeId` FOREIGN KEY (`UtilityTypeId`) REFERENCES `UtilityTypes` (`Id`) ON DELETE RESTRICT,
    CONSTRAINT `CK_RoomUtilitySettings_BillingMethod` CHECK (`BillingMethod` IN ('METERED', 'FIXED')),
    CONSTRAINT `CK_RoomUtilitySettings_Prices` CHECK ((`BillingMethod` = 'METERED' AND `UnitPrice` IS NOT NULL AND `UnitPrice` >= 0 AND `FixedMonthlyAmount` IS NULL) OR (`BillingMethod` = 'FIXED' AND `FixedMonthlyAmount` IS NOT NULL AND `FixedMonthlyAmount` >= 0 AND `UnitPrice` IS NULL)),
    CONSTRAINT `CK_RoomUtilitySettings_EffectiveDates` CHECK (`EffectiveTo` IS NULL OR `EffectiveTo` >= `EffectiveFrom`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `UtilityReadings` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `RentalContractId` BIGINT UNSIGNED NOT NULL,
    `UtilityTypeId` BIGINT UNSIGNED NOT NULL,
    `BillingMonth` TINYINT UNSIGNED NOT NULL,
    `BillingYear` SMALLINT UNSIGNED NOT NULL,
    `PreviousReading` DECIMAL(18, 3) NOT NULL,
    `CurrentReading` DECIMAL(18, 3) NOT NULL,
    `Consumption` DECIMAL(18, 3) GENERATED ALWAYS AS (`CurrentReading` - `PreviousReading`) STORED,
    `ReadingDate` DATETIME(6) NOT NULL,
    `RecordedByUserId` BIGINT UNSIGNED NOT NULL,
    `Note` VARCHAR(500) NULL,
    `CreatedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT `PK_UtilityReadings` PRIMARY KEY (`Id`),
    CONSTRAINT `UQ_UtilityReadings_Contract_Utility_Period` UNIQUE (`RentalContractId`, `UtilityTypeId`, `BillingYear`, `BillingMonth`),
    CONSTRAINT `FK_UtilityReadings_RentalContracts_ContractId` FOREIGN KEY (`RentalContractId`) REFERENCES `RentalContracts` (`Id`) ON DELETE RESTRICT,
    CONSTRAINT `FK_UtilityReadings_UtilityTypes_UtilityTypeId` FOREIGN KEY (`UtilityTypeId`) REFERENCES `UtilityTypes` (`Id`) ON DELETE RESTRICT,
    CONSTRAINT `FK_UtilityReadings_Users_RecordedByUserId` FOREIGN KEY (`RecordedByUserId`) REFERENCES `Users` (`Id`) ON DELETE RESTRICT,
    CONSTRAINT `CK_UtilityReadings_BillingMonth` CHECK (`BillingMonth` BETWEEN 1 AND 12),
    CONSTRAINT `CK_UtilityReadings_BillingYear` CHECK (`BillingYear` BETWEEN 2000 AND 2200),
    CONSTRAINT `CK_UtilityReadings_NonNegative` CHECK (`PreviousReading` >= 0 AND `CurrentReading` >= `PreviousReading`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `UtilityBills` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `RentalContractId` BIGINT UNSIGNED NOT NULL,
    `BillingMonth` TINYINT UNSIGNED NOT NULL,
    `BillingYear` SMALLINT UNSIGNED NOT NULL,
    `IssuedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    `DueDate` DATETIME(6) NOT NULL,
    `Status` VARCHAR(20) NOT NULL DEFAULT 'UNPAID',
    `PaidAt` DATETIME(6) NULL,
    `Note` VARCHAR(500) NULL,
    `CreatedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    `UpdatedAt` DATETIME(6) NULL,
    CONSTRAINT `PK_UtilityBills` PRIMARY KEY (`Id`),
    CONSTRAINT `UQ_UtilityBills_Contract_Period` UNIQUE (`RentalContractId`, `BillingYear`, `BillingMonth`),
    CONSTRAINT `FK_UtilityBills_RentalContracts_ContractId` FOREIGN KEY (`RentalContractId`) REFERENCES `RentalContracts` (`Id`) ON DELETE RESTRICT,
    CONSTRAINT `CK_UtilityBills_BillingMonth` CHECK (`BillingMonth` BETWEEN 1 AND 12),
    CONSTRAINT `CK_UtilityBills_BillingYear` CHECK (`BillingYear` BETWEEN 2000 AND 2200),
    CONSTRAINT `CK_UtilityBills_Status` CHECK (`Status` IN ('UNPAID', 'PAID', 'OVERDUE', 'CANCELLED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `UtilityBillDetails` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `UtilityBillId` BIGINT UNSIGNED NOT NULL,
    `UtilityTypeId` BIGINT UNSIGNED NOT NULL,
    `UtilityReadingId` BIGINT UNSIGNED NULL,
    `Description` VARCHAR(500) NULL,
    `PreviousReading` DECIMAL(18, 3) NULL,
    `CurrentReading` DECIMAL(18, 3) NULL,
    `Consumption` DECIMAL(18, 3) NOT NULL,
    `Unit` VARCHAR(30) NOT NULL,
    `UnitPrice` DECIMAL(18, 2) NOT NULL,
    `Amount` DECIMAL(18, 2) NOT NULL,
    `CreatedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT `PK_UtilityBillDetails` PRIMARY KEY (`Id`),
    CONSTRAINT `UQ_UtilityBillDetails_Bill_UtilityType` UNIQUE (`UtilityBillId`, `UtilityTypeId`),
    CONSTRAINT `FK_UtilityBillDetails_UtilityBills_BillId` FOREIGN KEY (`UtilityBillId`) REFERENCES `UtilityBills` (`Id`) ON DELETE CASCADE,
    CONSTRAINT `FK_UtilityBillDetails_UtilityTypes_UtilityTypeId` FOREIGN KEY (`UtilityTypeId`) REFERENCES `UtilityTypes` (`Id`) ON DELETE RESTRICT,
    CONSTRAINT `FK_UtilityBillDetails_UtilityReadings_ReadingId` FOREIGN KEY (`UtilityReadingId`) REFERENCES `UtilityReadings` (`Id`) ON DELETE RESTRICT,
    CONSTRAINT `CK_UtilityBillDetails_NonNegative` CHECK (`Consumption` >= 0 AND `UnitPrice` >= 0 AND `Amount` >= 0),
    CONSTRAINT `CK_UtilityBillDetails_Readings` CHECK ((`PreviousReading` IS NULL AND `CurrentReading` IS NULL) OR (`PreviousReading` IS NOT NULL AND `CurrentReading` IS NOT NULL AND `CurrentReading` >= `PreviousReading`))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `UtilityBillPayments` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `UtilityBillId` BIGINT UNSIGNED NOT NULL,
    `PaidByUserId` BIGINT UNSIGNED NOT NULL,
    `Amount` DECIMAL(18, 2) NOT NULL,
    `PaymentMethod` VARCHAR(30) NOT NULL,
    `Status` VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    `TransactionReference` VARCHAR(191) NULL,
    `PaidAt` DATETIME(6) NULL,
    `CreatedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    `Note` VARCHAR(500) NULL,
    CONSTRAINT `PK_UtilityBillPayments` PRIMARY KEY (`Id`),
    CONSTRAINT `UQ_UtilityBillPayments_TransactionReference` UNIQUE (`TransactionReference`),
    CONSTRAINT `FK_UtilityBillPayments_UtilityBills_BillId` FOREIGN KEY (`UtilityBillId`) REFERENCES `UtilityBills` (`Id`) ON DELETE RESTRICT,
    CONSTRAINT `FK_UtilityBillPayments_Users_PaidByUserId` FOREIGN KEY (`PaidByUserId`) REFERENCES `Users` (`Id`) ON DELETE RESTRICT,
    CONSTRAINT `CK_UtilityBillPayments_Amount` CHECK (`Amount` > 0),
    CONSTRAINT `CK_UtilityBillPayments_Method` CHECK (`PaymentMethod` IN ('CASH', 'BANK_TRANSFER', 'VNPAY', 'OTHER')),
    CONSTRAINT `CK_UtilityBillPayments_Status` CHECK (`Status` IN ('PENDING', 'SUCCESS', 'FAILED', 'REFUNDED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `MaintenanceRequests` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `RentalContractId` BIGINT UNSIGNED NOT NULL,
    `Title` VARCHAR(191) NOT NULL,
    `Description` TEXT NOT NULL,
    `Category` VARCHAR(50) NULL,
    `Priority` VARCHAR(20) NOT NULL DEFAULT 'MEDIUM',
    `Status` VARCHAR(30) NOT NULL DEFAULT 'OPEN',
    `OwnerResponse` TEXT NULL,
    `CreatedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    `UpdatedAt` DATETIME(6) NULL,
    `ResolvedAt` DATETIME(6) NULL,
    CONSTRAINT `PK_MaintenanceRequests` PRIMARY KEY (`Id`),
    CONSTRAINT `FK_MaintenanceRequests_RentalContracts_ContractId` FOREIGN KEY (`RentalContractId`) REFERENCES `RentalContracts` (`Id`) ON DELETE RESTRICT,
    CONSTRAINT `CK_MaintenanceRequests_Priority` CHECK (`Priority` IN ('LOW', 'MEDIUM', 'HIGH', 'URGENT')),
    CONSTRAINT `CK_MaintenanceRequests_Status` CHECK (`Status` IN ('OPEN', 'ACCEPTED', 'IN_PROGRESS', 'RESOLVED', 'REJECTED', 'CANCELLED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `MaintenanceRequestAttachments` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `MaintenanceRequestId` BIGINT UNSIGNED NOT NULL,
    `FileUrl` VARCHAR(2048) NOT NULL,
    `FileType` VARCHAR(50) NULL,
    `UploadedByUserId` BIGINT UNSIGNED NOT NULL,
    `CreatedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT `PK_MaintenanceRequestAttachments` PRIMARY KEY (`Id`),
    CONSTRAINT `FK_MaintenanceRequestAttachments_Requests_RequestId` FOREIGN KEY (`MaintenanceRequestId`) REFERENCES `MaintenanceRequests` (`Id`) ON DELETE CASCADE,
    CONSTRAINT `FK_MaintenanceRequestAttachments_Users_UploadedByUserId` FOREIGN KEY (`UploadedByUserId`) REFERENCES `Users` (`Id`) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `MaintenanceRequestHistories` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `MaintenanceRequestId` BIGINT UNSIGNED NOT NULL,
    `ChangedByUserId` BIGINT UNSIGNED NOT NULL,
    `OldStatus` VARCHAR(30) NULL,
    `NewStatus` VARCHAR(30) NOT NULL,
    `Note` TEXT NULL,
    `ChangedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT `PK_MaintenanceRequestHistories` PRIMARY KEY (`Id`),
    CONSTRAINT `FK_MaintenanceRequestHistories_Requests_RequestId` FOREIGN KEY (`MaintenanceRequestId`) REFERENCES `MaintenanceRequests` (`Id`) ON DELETE CASCADE,
    CONSTRAINT `FK_MaintenanceRequestHistories_Users_ChangedByUserId` FOREIGN KEY (`ChangedByUserId`) REFERENCES `Users` (`Id`) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `PostReports` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `PostId` BIGINT UNSIGNED NOT NULL,
    `ReporterUserId` BIGINT UNSIGNED NOT NULL,
    `Reason` VARCHAR(100) NOT NULL,
    `Description` TEXT NULL,
    `Status` VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    `ReviewedByUserId` BIGINT UNSIGNED NULL,
    `ReviewNote` TEXT NULL,
    `CreatedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    `ReviewedAt` DATETIME(6) NULL,
    CONSTRAINT `PK_PostReports` PRIMARY KEY (`Id`),
    CONSTRAINT `FK_PostReports_Posts_PostId` FOREIGN KEY (`PostId`) REFERENCES `Posts` (`Id`) ON DELETE RESTRICT,
    CONSTRAINT `FK_PostReports_Users_ReporterUserId` FOREIGN KEY (`ReporterUserId`) REFERENCES `Users` (`Id`) ON DELETE RESTRICT,
    CONSTRAINT `FK_PostReports_Users_ReviewedByUserId` FOREIGN KEY (`ReviewedByUserId`) REFERENCES `Users` (`Id`) ON DELETE RESTRICT,
    CONSTRAINT `CK_PostReports_Status` CHECK (`Status` IN ('PENDING', 'REVIEWING', 'ACCEPTED', 'REJECTED', 'CLOSED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `PostModerationChecks` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `PostId` BIGINT UNSIGNED NOT NULL,
    `ModelName` VARCHAR(191) NULL,
    `ModelVersion` VARCHAR(100) NULL,
    `RiskScore` DECIMAL(5, 4) NULL,
    `PredictedLabel` VARCHAR(50) NULL,
    `ReasonSummary` TEXT NULL,
    `EvidenceJson` JSON NULL,
    `ReviewStatus` VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    `ReviewedByUserId` BIGINT UNSIGNED NULL,
    `ReviewerNote` TEXT NULL,
    `CreatedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    `ReviewedAt` DATETIME(6) NULL,
    CONSTRAINT `PK_PostModerationChecks` PRIMARY KEY (`Id`),
    CONSTRAINT `FK_PostModerationChecks_Posts_PostId` FOREIGN KEY (`PostId`) REFERENCES `Posts` (`Id`) ON DELETE RESTRICT,
    CONSTRAINT `FK_PostModerationChecks_Users_ReviewedByUserId` FOREIGN KEY (`ReviewedByUserId`) REFERENCES `Users` (`Id`) ON DELETE RESTRICT,
    CONSTRAINT `CK_PostModerationChecks_RiskScore` CHECK (`RiskScore` IS NULL OR `RiskScore` BETWEEN 0 AND 1),
    CONSTRAINT `CK_PostModerationChecks_ReviewStatus` CHECK (`ReviewStatus` IN ('PENDING', 'CONFIRMED', 'REJECTED', 'NEEDS_REVIEW'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `AiSearchLogs` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `UserId` BIGINT UNSIGNED NULL,
    `QueryText` TEXT NOT NULL,
    `ParsedFiltersJson` JSON NULL,
    `ResultCount` INT UNSIGNED NULL,
    `ModelName` VARCHAR(191) NULL,
    `DurationMs` INT UNSIGNED NULL,
    `CreatedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT `PK_AiSearchLogs` PRIMARY KEY (`Id`),
    CONSTRAINT `FK_AiSearchLogs_Users_UserId` FOREIGN KEY (`UserId`) REFERENCES `Users` (`Id`) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE INDEX `IX_Hostels_Location` ON `Hostels` (`Province`, `District`, `Ward`);
CREATE INDEX `IX_Rooms_Status_Price` ON `Rooms` (`Status`, `Price`);
CREATE INDEX `IX_Posts_Status_CreatedAt` ON `Posts` (`Status`, `CreatedAt` DESC);
CREATE FULLTEXT INDEX `IX_Hostels_FullText` ON `Hostels` (`Name`, `Description`);
CREATE FULLTEXT INDEX `IX_Rooms_FullText` ON `Rooms` (`Title`, `Description`);
CREATE FULLTEXT INDEX `IX_Posts_FullText` ON `Posts` (`Title`, `Description`);
CREATE INDEX `IX_RoomAmenities_AmenityId_RoomId` ON `RoomAmenities` (`AmenityId`, `RoomId`);
CREATE INDEX `IX_RentalRequests_Renter_Status` ON `RentalRequests` (`RenterId`, `Status`, `SentAt` DESC);
CREATE INDEX `IX_RentalRequests_Room_Status` ON `RentalRequests` (`RoomId`, `Status`);
CREATE INDEX `IX_RentalContracts_Status_EndDate` ON `RentalContracts` (`Status`, `EndDate`);
CREATE INDEX `IX_RentalPayments_Status_DueDate` ON `RentalPayments` (`Status`, `DueDate`);
CREATE INDEX `IX_PaymentReminderEmailLogs_Contract_Period` ON `PaymentReminderEmailLogs` (`RentalContractId`, `BillingYear`, `BillingMonth`, `SentAt`);
CREATE INDEX `IX_ChatMessages_Conversation_SentAt` ON `ChatMessages` (`ConversationId`, `SentAt`);
CREATE INDEX `IX_UtilityReadings_Contract_Period` ON `UtilityReadings` (`RentalContractId`, `BillingYear`, `BillingMonth`);
CREATE INDEX `IX_UtilityBills_Status_DueDate` ON `UtilityBills` (`Status`, `DueDate`);
CREATE INDEX `IX_MaintenanceRequests_Contract_Status_CreatedAt` ON `MaintenanceRequests` (`RentalContractId`, `Status`, `CreatedAt`);
CREATE INDEX `IX_PostReports_Status_CreatedAt` ON `PostReports` (`Status`, `CreatedAt`);
CREATE INDEX `IX_PostModerationChecks_Post_CreatedAt` ON `PostModerationChecks` (`PostId`, `CreatedAt` DESC);
CREATE INDEX `IX_PostModerationChecks_Status_RiskScore` ON `PostModerationChecks` (`ReviewStatus`, `RiskScore` DESC);
CREATE INDEX `IX_AiSearchLogs_User_CreatedAt` ON `AiSearchLogs` (`UserId`, `CreatedAt`);

CREATE VIEW `AvailablePosts` AS
SELECT
    `p`.`Id` AS `PostId`,
    `p`.`RoomId`,
    `r`.`HostelId`,
    `h`.`OwnerId`,
    `p`.`Title`,
    `p`.`Description`,
    `r`.`Price`,
    `r`.`Deposit`,
    `r`.`Area`,
    `h`.`Address`,
    `h`.`Ward`,
    `h`.`District`,
    `h`.`Province`,
    `h`.`Latitude`,
    `h`.`Longitude`,
    `p`.`CreatedAt`
FROM `Posts` AS `p`
INNER JOIN `Rooms` AS `r` ON `r`.`Id` = `p`.`RoomId`
INNER JOIN `Hostels` AS `h` ON `h`.`Id` = `r`.`HostelId`
WHERE `p`.`Status` = 'PUBLISHED'
  AND `r`.`Status` = 'AVAILABLE'
  AND NOT EXISTS (
      SELECT 1
      FROM `RentalContracts` AS `rc`
      WHERE `rc`.`RoomId` = `r`.`Id`
        AND `rc`.`Status` = 'ACTIVE'
  );

CREATE VIEW `UtilityBillTotals` AS
SELECT
    `ub`.`Id` AS `UtilityBillId`,
    COALESCE(SUM(`ubd`.`Amount`), 0) AS `TotalAmount`
FROM `UtilityBills` AS `ub`
LEFT JOIN `UtilityBillDetails` AS `ubd` ON `ubd`.`UtilityBillId` = `ub`.`Id`
GROUP BY `ub`.`Id`;

CREATE VIEW `RoomReviewAggregates` AS
SELECT
    `rr`.`RoomId`,
    COUNT(`rv`.`Id`) AS `ReviewCount`,
    CAST(AVG(`rv`.`Rating`) AS DECIMAL(4, 2)) AS `AverageRating`
FROM `RentalRequests` AS `rr`
INNER JOIN `RentalContracts` AS `rc` ON `rc`.`RentalRequestId` = `rr`.`Id`
LEFT JOIN `Reviews` AS `rv` ON `rv`.`RentalContractId` = `rc`.`Id`
GROUP BY `rr`.`RoomId`;

CREATE VIEW `OwnerReputationSummaries` AS
SELECT
    `u`.`Id` AS `OwnerId`,
    COUNT(DISTINCT `rv`.`Id`) AS `ReviewCount`,
    CAST(AVG(`rv`.`OwnerRating`) AS DECIMAL(4, 2)) AS `AverageRating`
FROM `Users` AS `u`
INNER JOIN `Accounts` AS `a` ON `a`.`Id` = `u`.`AccountId` AND `a`.`Role` = 'OWNER'
LEFT JOIN `RentalContracts` AS `rc` ON `rc`.`OwnerId` = `u`.`Id`
LEFT JOIN `Reviews` AS `rv` ON `rv`.`RentalContractId` = `rc`.`Id`
GROUP BY `u`.`Id`;

INSERT INTO `UtilityTypes` (`Code`, `Name`, `Unit`) VALUES
    ('ELECTRICITY', 'Điện', 'kWh'),
    ('WATER', 'Nước', 'm3');

INSERT INTO `Amenities` (`Code`, `Name`, `Category`) VALUES
    ('MEZZANINE', 'Gác lửng', 'ROOM_FEATURE'),
    ('AIR_CONDITIONER', 'Máy lạnh', 'APPLIANCE'),
    ('PRIVATE_BATHROOM', 'Nhà vệ sinh riêng', 'ROOM_FEATURE'),
    ('COOKING_ALLOWED', 'Cho phép nấu ăn', 'POLICY'),
    ('PARKING', 'Chỗ để xe', 'FACILITY');

DELIMITER $$

CREATE TRIGGER `TR_Reviews_RequireCompletedContract_Insert`
BEFORE INSERT ON `Reviews`
FOR EACH ROW
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM `RentalContracts` AS `rc`
        WHERE `rc`.`Id` = NEW.RentalContractId
          AND `rc`.`Status` = 'COMPLETED'
          AND `rc`.`RenterId` = NEW.ReviewerUserId
    ) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Only the renter on a completed contract may submit a review';
    END IF;
END$$

CREATE TRIGGER `TR_Reviews_RequireCompletedContract_Update`
BEFORE UPDATE ON `Reviews`
FOR EACH ROW
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM `RentalContracts` AS `rc`
        WHERE `rc`.`Id` = NEW.RentalContractId
          AND `rc`.`Status` = 'COMPLETED'
          AND `rc`.`RenterId` = NEW.ReviewerUserId
    ) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Only the renter on a completed contract may submit a review';
    END IF;
END$$

CREATE TRIGGER `TR_RentalContracts_StartAsDraft_Insert`
BEFORE INSERT ON `RentalContracts`
FOR EACH ROW
BEGIN
    IF NEW.Status <> 'DRAFT' THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'A contract must start as a draft';
    END IF;
END$$

CREATE TRIGGER `TR_RentalContracts_ValidateInsert`
BEFORE INSERT ON `RentalContracts`
FOR EACH ROW
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM `RentalRequests` AS `rr`
        INNER JOIN `Rooms` AS `r` ON `r`.`Id` = `rr`.`RoomId`
        INNER JOIN `Hostels` AS `h` ON `h`.`Id` = `r`.`HostelId`
        WHERE `rr`.`Id` = NEW.RentalRequestId
          AND `rr`.`RoomId` = NEW.RoomId
          AND `rr`.`RenterId` = NEW.RenterId
          AND `h`.`OwnerId` = NEW.OwnerId
    ) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Contract owner, renter, room and rental request must match';
    END IF;
END$$

CREATE TRIGGER `TR_RentalContracts_RequireAcceptedRequest_Update`
BEFORE UPDATE ON `RentalContracts`
FOR EACH ROW
BEGIN
    IF (OLD.Status = 'DRAFT' AND NEW.Status NOT IN ('DRAFT', 'PENDING_SIGNATURE', 'ACTIVE', 'CANCELLED'))
       OR (OLD.Status = 'PENDING_SIGNATURE' AND NEW.Status NOT IN ('PENDING_SIGNATURE', 'ACTIVE', 'CANCELLED'))
       OR (OLD.Status = 'ACTIVE' AND NEW.Status NOT IN ('ACTIVE', 'COMPLETED', 'TERMINATED'))
       OR (OLD.Status IN ('COMPLETED', 'CANCELLED', 'TERMINATED') AND NEW.Status <> OLD.Status) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Invalid rental contract status transition';
    END IF;
    IF NEW.Status = 'ACTIVE'
       AND OLD.Status <> 'ACTIVE'
       AND (
           NOT EXISTS (
        SELECT 1
        FROM `RentalRequests` AS `rr`
        INNER JOIN `Rooms` AS `r` ON `r`.`Id` = `rr`.`RoomId`
        INNER JOIN `Hostels` AS `h` ON `h`.`Id` = `r`.`HostelId`
        WHERE `rr`.`Id` = NEW.RentalRequestId
          AND `rr`.`RoomId` = NEW.RoomId
          AND `rr`.`RenterId` = NEW.RenterId
          AND `rr`.`RequestType` = 'RENT'
          AND `rr`.`Status` = 'ACCEPTED'
          AND `r`.`Status` = 'AVAILABLE'
          AND `h`.`OwnerId` = NEW.OwnerId
           )
           OR NOT EXISTS (SELECT 1 FROM `ContractSignatures` WHERE `RentalContractId` = NEW.Id AND `SignerRole` = 'OWNER')
           OR NOT EXISTS (SELECT 1 FROM `ContractSignatures` WHERE `RentalContractId` = NEW.Id AND `SignerRole` = 'RENTER')
       ) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'An active contract requires an accepted request from the renter for an available room and its current owner';
    END IF;
    IF NEW.RentalRequestId <> OLD.RentalRequestId
       OR NEW.RoomId <> OLD.RoomId
       OR NEW.OwnerId <> OLD.OwnerId
       OR NEW.RenterId <> OLD.RenterId THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Contract parties and room cannot be changed after contract creation';
    END IF;
END$$

CREATE TRIGGER `TR_RentalContracts_UpdateRoomAndPostAfterUpdate`
AFTER UPDATE ON `RentalContracts`
FOR EACH ROW
BEGIN
    IF OLD.Status <> 'ACTIVE' AND NEW.Status = 'ACTIVE' THEN
        UPDATE `Rooms` SET `Status` = 'RENTED' WHERE `Id` = NEW.RoomId;
        UPDATE `Posts` SET `Status` = 'RENTED' WHERE `RoomId` = NEW.RoomId AND `Status` = 'PUBLISHED';
    ELSEIF OLD.Status = 'ACTIVE' AND NEW.Status <> 'ACTIVE' THEN
        UPDATE `Rooms` SET `Status` = 'AVAILABLE' WHERE `Id` = OLD.RoomId AND `Status` = 'RENTED';
        UPDATE `Posts` SET `Status` = 'PUBLISHED' WHERE `RoomId` = OLD.RoomId AND `Status` = 'RENTED';
    END IF;
END$$

CREATE TRIGGER `TR_ContractSignatures_RequireParty_Insert`
BEFORE INSERT ON `ContractSignatures`
FOR EACH ROW
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM `RentalContracts` AS `rc`
        WHERE `rc`.`Id` = NEW.RentalContractId
          AND ((NEW.SignerRole = 'OWNER' AND NEW.SignerUserId = `rc`.`OwnerId`)
            OR (NEW.SignerRole = 'RENTER' AND NEW.SignerUserId = `rc`.`RenterId`))
    ) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Only the contract owner and renter may sign the contract';
    END IF;
END$$

CREATE TRIGGER `TR_ContractSignatures_RequireParty_Update`
BEFORE UPDATE ON `ContractSignatures`
FOR EACH ROW
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM `RentalContracts` AS `rc`
        WHERE `rc`.`Id` = NEW.RentalContractId
          AND ((NEW.SignerRole = 'OWNER' AND NEW.SignerUserId = `rc`.`OwnerId`)
            OR (NEW.SignerRole = 'RENTER' AND NEW.SignerUserId = `rc`.`RenterId`))
    ) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Only the contract owner and renter may sign the contract';
    END IF;
END$$

CREATE TRIGGER `TR_ChatMessages_RequireParticipant_Insert`
BEFORE INSERT ON `ChatMessages`
FOR EACH ROW
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM `ChatConversations` AS `cc`
        INNER JOIN `Posts` AS `p` ON `p`.`Id` = `cc`.`PostId`
        INNER JOIN `Rooms` AS `r` ON `r`.`Id` = `p`.`RoomId`
        INNER JOIN `Hostels` AS `h` ON `h`.`Id` = `r`.`HostelId`
        WHERE `cc`.`Id` = NEW.ConversationId
          AND (`cc`.`RenterId` = NEW.SenderId OR `h`.`OwnerId` = NEW.SenderId)
    ) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Only a conversation participant may send a message';
    END IF;
END$$

CREATE TRIGGER `TR_ChatMessages_RequireParticipant_Update`
BEFORE UPDATE ON `ChatMessages`
FOR EACH ROW
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM `ChatConversations` AS `cc`
        INNER JOIN `Posts` AS `p` ON `p`.`Id` = `cc`.`PostId`
        INNER JOIN `Rooms` AS `r` ON `r`.`Id` = `p`.`RoomId`
        INNER JOIN `Hostels` AS `h` ON `h`.`Id` = `r`.`HostelId`
        WHERE `cc`.`Id` = NEW.ConversationId
          AND (`cc`.`RenterId` = NEW.SenderId OR `h`.`OwnerId` = NEW.SenderId)
    ) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Only a conversation participant may send a message';
    END IF;
END$$

CREATE TRIGGER `TR_PaymentProofs_RequireRenter_Insert`
BEFORE INSERT ON `PaymentProofs`
FOR EACH ROW
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM `RentalPayments` AS `rp`
        INNER JOIN `RentalContracts` AS `rc` ON `rc`.`Id` = `rp`.`RentalContractId`
        WHERE `rp`.`Id` = NEW.RentalPaymentId
          AND `rc`.`RenterId` = NEW.SubmittedByUserId
    ) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Only the renter on the contract may submit payment proof';
    END IF;
END$$

CREATE TRIGGER `TR_PaymentProofs_RequireRenter_Update`
BEFORE UPDATE ON `PaymentProofs`
FOR EACH ROW
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM `RentalPayments` AS `rp`
        INNER JOIN `RentalContracts` AS `rc` ON `rc`.`Id` = `rp`.`RentalContractId`
        WHERE `rp`.`Id` = NEW.RentalPaymentId
          AND `rc`.`RenterId` = NEW.SubmittedByUserId
    ) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Only the renter on the contract may submit payment proof';
    END IF;
END$$

DELIMITER ;
