-- The new administrative model has two levels (Province -> Ward).
-- District is obsolete; keep the database schema aligned with the domain model.
DROP VIEW IF EXISTS `AvailablePosts`;

DROP INDEX `IX_Hostels_Location` ON `Hostels`;
ALTER TABLE `Hostels` DROP COLUMN `District`;
CREATE INDEX `IX_Hostels_Location` ON `Hostels` (`Province`, `Ward`);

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
