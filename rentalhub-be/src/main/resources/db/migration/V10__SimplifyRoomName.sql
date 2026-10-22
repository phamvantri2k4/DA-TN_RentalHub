-- Rooms previously stored both RoomNumber and Title. A room now has a single name,
-- so collapse the two columns into Name and keep names unique inside a hostel.
-- The guards make this migration safe to rerun after a partially applied failure.

SET @drop_fulltext = (
    SELECT IF(COUNT(*) > 0,
        'ALTER TABLE `Rooms` DROP INDEX `IX_Rooms_FullText`',
        'DO 0')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'Rooms'
      AND INDEX_NAME = 'IX_Rooms_FullText'
);
PREPARE stmt FROM @drop_fulltext;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- MySQL needs another index on HostelId while the old unique index is dropped,
-- because that index currently supports FK_Rooms_Hostels_HostelId.
SET @create_hostel_index = (
    SELECT IF(COUNT(*) = 0,
        'CREATE INDEX `IX_Rooms_HostelId` ON `Rooms` (`HostelId`)',
        'DO 0')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'Rooms'
      AND INDEX_NAME = 'IX_Rooms_HostelId'
);
PREPARE stmt FROM @create_hostel_index;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @drop_old_unique = (
    SELECT IF(COUNT(*) > 0,
        'ALTER TABLE `Rooms` DROP INDEX `UQ_Rooms_Hostel_RoomNumber`',
        'DO 0')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'Rooms'
      AND INDEX_NAME = 'UQ_Rooms_Hostel_RoomNumber'
);
PREPARE stmt FROM @drop_old_unique;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @drop_room_number = (
    SELECT IF(COUNT(*) > 0,
        'ALTER TABLE `Rooms` DROP COLUMN `RoomNumber`',
        'DO 0')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'Rooms'
      AND COLUMN_NAME = 'RoomNumber'
);
PREPARE stmt FROM @drop_room_number;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @rename_title = (
    SELECT IF(
        EXISTS(SELECT 1 FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'Rooms' AND COLUMN_NAME = 'Title')
        AND NOT EXISTS(SELECT 1 FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'Rooms' AND COLUMN_NAME = 'Name'),
        'ALTER TABLE `Rooms` CHANGE COLUMN `Title` `Name` VARCHAR(200) NOT NULL',
        'DO 0')
);
PREPARE stmt FROM @rename_title;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @add_new_unique = (
    SELECT IF(COUNT(*) = 0,
        'ALTER TABLE `Rooms` ADD CONSTRAINT `UQ_Rooms_Hostel_Name` UNIQUE (`HostelId`, `Name`)',
        'DO 0')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'Rooms'
      AND INDEX_NAME = 'UQ_Rooms_Hostel_Name'
);
PREPARE stmt FROM @add_new_unique;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- The new unique index starts with HostelId, so it now supports the foreign key.
SET @drop_hostel_index = (
    SELECT IF(COUNT(*) > 0,
        'ALTER TABLE `Rooms` DROP INDEX `IX_Rooms_HostelId`',
        'DO 0')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'Rooms'
      AND INDEX_NAME = 'IX_Rooms_HostelId'
);
PREPARE stmt FROM @drop_hostel_index;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @create_fulltext = (
    SELECT IF(COUNT(*) = 0,
        'CREATE FULLTEXT INDEX `IX_Rooms_FullText` ON `Rooms` (`Name`, `Description`)',
        'DO 0')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'Rooms'
      AND INDEX_NAME = 'IX_Rooms_FullText'
);
PREPARE stmt FROM @create_fulltext;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
