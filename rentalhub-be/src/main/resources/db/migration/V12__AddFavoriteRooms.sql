-- A renter can save rooms to revisit them later. Favorites belong to the user
-- profile so they disappear together with the account or the room.
CREATE TABLE `FavoriteRooms` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `UserId` BIGINT UNSIGNED NOT NULL,
    `RoomId` BIGINT UNSIGNED NOT NULL,
    `CreatedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT `PK_FavoriteRooms` PRIMARY KEY (`Id`),
    CONSTRAINT `UQ_FavoriteRooms_User_Room` UNIQUE (`UserId`, `RoomId`),
    CONSTRAINT `FK_FavoriteRooms_Users_UserId` FOREIGN KEY (`UserId`) REFERENCES `Users` (`Id`) ON DELETE CASCADE,
    CONSTRAINT `FK_FavoriteRooms_Rooms_RoomId` FOREIGN KEY (`RoomId`) REFERENCES `Rooms` (`Id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE INDEX `IX_FavoriteRooms_User_CreatedAt` ON `FavoriteRooms` (`UserId`, `CreatedAt` DESC);
CREATE INDEX `IX_FavoriteRooms_RoomId` ON `FavoriteRooms` (`RoomId`);
