-- Chat 1-1 theo cặp người dùng: một người thuê và một chủ trọ chỉ có một
-- hội thoại, dù họ trao đổi qua nhiều tin đăng. Ngữ cảnh tin đăng được giữ
-- ở cấp từng tin nhắn (ChatMessages.PostId); ChatConversations.PostId chỉ là
-- ngữ cảnh gần nhất đang mở.
--
-- Migration này:
--   1. Thêm OwnerId vào hội thoại và PostId vào tin nhắn.
--   2. Gộp các hội thoại trùng cặp (RenterId, OwnerId), giữ toàn bộ tin nhắn.
--   3. Đổi unique constraint từ (PostId, RenterId) sang (OwnerId, RenterId).
--   4. Cho phép xóa tin đăng mà không xóa lịch sử chat (FK SET NULL).
--   5. Đổi UpdatedAt thành mốc hoạt động cuối do service quản lý, không tự
--      nhảy khi chỉ đánh dấu đã đọc.

DROP TRIGGER IF EXISTS `TR_ChatMessages_RequireParticipant_Insert`;
DROP TRIGGER IF EXISTS `TR_ChatMessages_RequireParticipant_Update`;

ALTER TABLE `ChatConversations`
    ADD COLUMN `OwnerId` BIGINT UNSIGNED NULL AFTER `RenterId`;

ALTER TABLE `ChatMessages`
    ADD COLUMN `PostId` BIGINT UNSIGNED NULL AFTER `ConversationId`;

-- Ngữ cảnh ban đầu của từng tin nhắn là tin đăng của hội thoại chứa nó.
UPDATE `ChatMessages` m
JOIN `ChatConversations` c ON c.`Id` = m.`ConversationId`
SET m.`PostId` = c.`PostId`;

-- Chủ trọ suy ra từ tin đăng của hội thoại.
UPDATE `ChatConversations` c
JOIN `Posts` p ON p.`Id` = c.`PostId`
JOIN `Rooms` r ON r.`Id` = p.`RoomId`
JOIN `Hostels` h ON h.`Id` = r.`HostelId`
SET c.`OwnerId` = h.`OwnerId`;

-- Chọn hội thoại giữ lại cho mỗi cặp: hội thoại có hoạt động gần nhất.
CREATE TEMPORARY TABLE `ChatConversationKeeper` AS
SELECT `KeeperId`, `RenterId`, `OwnerId`
FROM (
    SELECT `Id` AS `KeeperId`,
           `RenterId`,
           `OwnerId`,
           ROW_NUMBER() OVER (
               PARTITION BY `RenterId`, `OwnerId`
               ORDER BY `UpdatedAt` DESC, `Id` DESC
           ) AS `rn`
    FROM `ChatConversations`
    WHERE `OwnerId` IS NOT NULL
) ranked
WHERE `rn` = 1;

-- Chuyển toàn bộ tin nhắn của các hội thoại trùng về hội thoại giữ lại.
UPDATE `ChatMessages` m
JOIN `ChatConversations` c ON c.`Id` = m.`ConversationId`
JOIN `ChatConversationKeeper` kp
    ON kp.`RenterId` = c.`RenterId` AND kp.`OwnerId` = c.`OwnerId`
SET m.`ConversationId` = kp.`KeeperId`
WHERE m.`ConversationId` <> kp.`KeeperId`;

-- Gộp mốc đã đọc và thời điểm tạo sớm nhất để không mất trạng thái chưa đọc.
UPDATE `ChatConversations` k
JOIN `ChatConversationKeeper` kp ON kp.`KeeperId` = k.`Id`
JOIN (
    SELECT `RenterId`,
           `OwnerId`,
           MIN(`CreatedAt`) AS `FirstCreatedAt`,
           MAX(`OwnerLastReadAt`) AS `LastOwnerReadAt`,
           MAX(`RenterLastReadAt`) AS `LastRenterReadAt`
    FROM `ChatConversations`
    GROUP BY `RenterId`, `OwnerId`
) agg ON agg.`RenterId` = k.`RenterId` AND agg.`OwnerId` = k.`OwnerId`
SET k.`CreatedAt` = agg.`FirstCreatedAt`,
    k.`OwnerLastReadAt` = agg.`LastOwnerReadAt`,
    k.`RenterLastReadAt` = agg.`LastRenterReadAt`;

-- Xóa các hội thoại trùng sau khi đã chuyển hết tin nhắn.
DELETE c
FROM `ChatConversations` c
JOIN `ChatConversationKeeper` kp
    ON kp.`RenterId` = c.`RenterId` AND kp.`OwnerId` = c.`OwnerId`
WHERE c.`Id` <> kp.`KeeperId`;

-- Ngữ cảnh gần nhất của hội thoại giữ lại = tin đăng của tin nhắn mới nhất
-- sau khi đã gộp toàn bộ tin nhắn về hội thoại giữ lại. Chạy sau bước xóa
-- hội thoại trùng để không vướng unique cũ (PostId, RenterId).
UPDATE `ChatConversations` k
JOIN (
    SELECT `ConversationId`, `PostId`
    FROM (
        SELECT m.`ConversationId`,
               m.`PostId`,
               ROW_NUMBER() OVER (
                   PARTITION BY m.`ConversationId`
                   ORDER BY m.`SentAt` DESC, m.`Id` DESC
               ) AS `rn`
        FROM `ChatMessages` m
        WHERE m.`PostId` IS NOT NULL
    ) ranked_messages
    WHERE `rn` = 1
) latest ON latest.`ConversationId` = k.`Id`
SET k.`PostId` = latest.`PostId`;

DROP TEMPORARY TABLE `ChatConversationKeeper`;

-- UpdatedAt chỉ đổi khi có tin nhắn mới; việc đánh dấu đã đọc không làm
-- hội thoại nhảy vị trí trong danh sách.
ALTER TABLE `ChatConversations`
    MODIFY COLUMN `UpdatedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6);

UPDATE `ChatConversations` c
LEFT JOIN (
    SELECT `ConversationId`, MAX(`SentAt`) AS `LastSentAt`
    FROM `ChatMessages`
    GROUP BY `ConversationId`
) m ON m.`ConversationId` = c.`Id`
SET c.`UpdatedAt` = COALESCE(m.`LastSentAt`, c.`CreatedAt`);

ALTER TABLE `ChatConversations`
    DROP FOREIGN KEY `FK_ChatConversations_Posts_PostId`;

ALTER TABLE `ChatConversations`
    DROP INDEX `UQ_ChatConversations_Post_Renter`;

ALTER TABLE `ChatConversations`
    MODIFY COLUMN `PostId` BIGINT UNSIGNED NULL,
    MODIFY COLUMN `OwnerId` BIGINT UNSIGNED NOT NULL;

ALTER TABLE `ChatConversations`
    ADD CONSTRAINT `UQ_ChatConversations_Owner_Renter` UNIQUE (`OwnerId`, `RenterId`),
    ADD CONSTRAINT `FK_ChatConversations_Users_OwnerId`
        FOREIGN KEY (`OwnerId`) REFERENCES `Users` (`Id`) ON DELETE RESTRICT,
    ADD CONSTRAINT `FK_ChatConversations_Posts_PostId`
        FOREIGN KEY (`PostId`) REFERENCES `Posts` (`Id`) ON DELETE SET NULL;

ALTER TABLE `ChatMessages`
    ADD CONSTRAINT `FK_ChatMessages_Posts_PostId`
        FOREIGN KEY (`PostId`) REFERENCES `Posts` (`Id`) ON DELETE SET NULL;

DELIMITER $$

CREATE TRIGGER `TR_ChatMessages_RequireParticipant_Insert`
BEFORE INSERT ON `ChatMessages`
FOR EACH ROW
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM `ChatConversations` AS `cc`
        WHERE `cc`.`Id` = NEW.ConversationId
          AND (`cc`.`RenterId` = NEW.SenderId OR `cc`.`OwnerId` = NEW.SenderId)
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
        WHERE `cc`.`Id` = NEW.ConversationId
          AND (`cc`.`RenterId` = NEW.SenderId OR `cc`.`OwnerId` = NEW.SenderId)
    ) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Only a conversation participant may send a message';
    END IF;
END$$

DELIMITER ;
