-- Room images are owned by the room, not by a post. Posts can reuse this
-- gallery later without copying image rows or URLs between listings.
CREATE TABLE `RoomImages` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `RoomId` BIGINT UNSIGNED NOT NULL,
    `ImageUrl` VARCHAR(2048) NOT NULL,
    `DeleteUrl` VARCHAR(2048) NULL,
    `SortOrder` SMALLINT UNSIGNED NOT NULL DEFAULT 0,
    `CreatedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT `PK_RoomImages` PRIMARY KEY (`Id`),
    CONSTRAINT `UQ_RoomImages_Room_SortOrder` UNIQUE (`RoomId`, `SortOrder`),
    CONSTRAINT `FK_RoomImages_Rooms_RoomId` FOREIGN KEY (`RoomId`) REFERENCES `Rooms` (`Id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
