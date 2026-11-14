-- ==========================================================================
-- V28: AI Natural Language Room Search
-- Bảng lưu tài liệu embedding cho RAG semantic search, bộ nhớ geocoding,
-- và hội thoại chatbot tìm phòng bằng AI. MySQL vẫn là nguồn dữ liệu chuẩn;
-- bảng dưới đây chỉ là dữ liệu phụ trợ cho AI Search và có thể tái đồng bộ.
-- ==========================================================================

-- Tài liệu embedding của từng bài đăng (1 dòng / 1 bài đăng).
CREATE TABLE `PostSearchDocuments` (
    `PostId` BIGINT UNSIGNED NOT NULL,
    `RoomId` BIGINT UNSIGNED NOT NULL,
    `ContentHash` CHAR(64) NOT NULL,
    `Document` MEDIUMTEXT NOT NULL,
    `Embedding` MEDIUMTEXT NULL,
    `EmbeddingModel` VARCHAR(100) NOT NULL DEFAULT 'local-hash',
    `Dimensions` INT NOT NULL DEFAULT 0,
    `SyncStatus` VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    `LastError` VARCHAR(500) NULL,
    `SyncedAt` DATETIME(6) NULL,
    `UpdatedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (`PostId`),
    KEY `IX_PostSearchDocuments_RoomId` (`RoomId`),
    KEY `IX_PostSearchDocuments_SyncStatus` (`SyncStatus`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Ca: bảng PostImages không còn dùng; ảnh bìa lấy trực tiếp từ RoomImages,
-- nên không cần cột ảnh trong tài liệu embedding.

-- Bộ nhớ địa điểm tham chiếu + kết quả geocoding (tránh gọi dịch vụ ngoài lặp lại).
CREATE TABLE `GeocodingCache` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `QueryKey` VARCHAR(255) NOT NULL,
    `QueryText` VARCHAR(255) NOT NULL,
    `Latitude` DECIMAL(10,7) NOT NULL,
    `Longitude` DECIMAL(10,7) NOT NULL,
    `DisplayName` VARCHAR(500) NOT NULL,
    `Source` VARCHAR(30) NOT NULL,
    `FetchedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (`Id`),
    UNIQUE KEY `UQ_GeocodingCache_QueryKey` (`QueryKey`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Điểm tham chiếu đã xác minh (nguồn OSM hoặc sổ địa chính) — seed có chủ đích,
-- KHÔNG phải dữ liệu tin đăng giả. QueryKey theo chuẩn chuẩn hóa không dấu của hệ thống.
INSERT INTO `GeocodingCache` (`QueryKey`, `QueryText`, `Latitude`, `Longitude`, `DisplayName`, `Source`) VALUES
('dai hoc quy nhon', 'Đại học Quy Nhơn', 13.7593966, 109.2172639, 'Đại học Quy Nhơn, 170 An Dương Vương, Quy Nhơn', 'OSM'),
('dai hoc quy nho', 'Đại học Quy Nhơn', 13.7593966, 109.2172639, 'Đại học Quy Nhơn, 170 An Dương Vương, Quy Nhơn', 'OSM'),
('dh quy nhon', 'ĐH Quy Nhơn', 13.7593966, 109.2172639, 'Đại học Quy Nhơn, 170 An Dương Vương, Quy Nhơn', 'OSM'),
('truong dai hoc quy nhon', 'Trường Đại học Quy Nhơn', 13.7593966, 109.2172639, 'Đại học Quy Nhơn, 170 An Dương Vương, Quy Nhơn', 'OSM'),
('benh vien da khoa trung tam tinh gia lai', 'Bệnh viện Đa khoa trung tâm tỉnh Gia Lai', 13.7674467, 109.2258996, 'Bệnh viện Đa khoa trung tâm tỉnh Gia Lai, Nguyễn Huệ, Quy Nhơn', 'OSM'),
('benh vien binh dinh', 'Bệnh viện tỉnh Bình Định', 13.7674467, 109.2258996, 'Bệnh viện Đa khoa trung tâm tỉnh Gia Lai (Quy Nhơn)', 'OSM'),
('cho lon quy nhon', 'Chợ Lớn Quy Nhơn', 13.7555272, 109.2087880, 'Chợ Lớn, Nguyễn Thái Học, Quy Nhơn', 'OSM'),
('cho lon', 'Chợ Lớn', 13.7555272, 109.2087880, 'Chợ Lớn, Nguyễn Thái Học, Quy Nhơn', 'OSM'),
('khu cong nghiep nhan hoa a', 'Khu công nghiệp Nhơn Hội A', 13.8263616, 109.2729090, 'Khu công nghiệp Nhơn Hội A, Quy Nhơn', 'OSM'),
('khu cong nghiep nhan hoa', 'Khu công nghiệp Nhơn Hội', 13.8263616, 109.2729090, 'Khu công nghiệp Nhơn Hội A, Quy Nhơn', 'OSM'),
('cong nghiep nhan binh', 'Khu công nghiệp Nhơn Bình', 13.7942188, 109.2003923, 'Khu công nghiệp Nhơn Bình, Quy Nhơn', 'OSM');

-- Hội thoại chatbot AI tìm phòng (theo người dùng).
CREATE TABLE `AiSearchConversations` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `UserId` BIGINT UNSIGNED NOT NULL,
    `CreatedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    `UpdatedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (`Id`),
    KEY `IX_AiSearchConversations_User_UpdatedAt` (`UserId`, `UpdatedAt`),
    CONSTRAINT `FK_AiSearchConversations_Users_UserId` FOREIGN KEY (`UserId`) REFERENCES `Users` (`Id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Tin nhắn của hội thoại AI tìm phòng (lưu criteria JSON để ghép ngữ cảnh lượt sau).
CREATE TABLE `AiSearchMessages` (
    `Id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `ConversationId` BIGINT UNSIGNED NOT NULL,
    `Role` VARCHAR(20) NOT NULL,
    `Content` TEXT NOT NULL,
    `CriteriaJson` MEDIUMTEXT NULL,
    `ResultCount` INT NULL,
    `CreatedAt` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (`Id`),
    KEY `IX_AiSearchMessages_Conversation` (`ConversationId`, `Id`),
    CONSTRAINT `FK_AiSearchMessages_Conversations_ConversationId` FOREIGN KEY (`ConversationId`) REFERENCES `AiSearchConversations` (`Id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
