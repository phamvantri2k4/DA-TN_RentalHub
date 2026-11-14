CREATE TABLE `RoomReviewSummaryStates` (
    `RoomId` BIGINT UNSIGNED NOT NULL,
    `Summary` TEXT NULL,
    `PositiveAspectsJson` JSON NULL,
    `NegativeAspectsJson` JSON NULL,
    `AspectStatisticsJson` JSON NULL,
    `Status` VARCHAR(20) NOT NULL DEFAULT 'DIRTY',
    `SourceReviewCount` BIGINT NOT NULL DEFAULT 0,
    `LastSummarizedAt` DATETIME(6) NULL,
    `LastError` VARCHAR(500) NULL,
    CONSTRAINT `PK_RoomReviewSummaryStates` PRIMARY KEY (`RoomId`),
    CONSTRAINT `CK_RoomReviewSummaryStates_Status` CHECK (`Status` IN ('DIRTY', 'READY', 'FAILED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
