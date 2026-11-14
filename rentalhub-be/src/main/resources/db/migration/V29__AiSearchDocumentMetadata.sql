-- ==========================================================================
-- V29: Metadata cho tài liệu AI Search (Metadata-aware RAG)
-- Tách rõ pageContent (văn bản dùng để embedding/truy xuất ngữ nghĩa) và
-- metadata (các trường định danh/lọc: postId, roomId, ownerId, price, area,
-- status, address, amenities...). MySQL vẫn là nguồn dữ liệu chuẩn; cột này
-- chỉ là bản sao phục vụ Vector Store và có thể tái đồng bộ bất cứ lúc nào.
-- ==========================================================================

ALTER TABLE `PostSearchDocuments`
    ADD COLUMN `Metadata` MEDIUMTEXT NULL AFTER `Document`;
