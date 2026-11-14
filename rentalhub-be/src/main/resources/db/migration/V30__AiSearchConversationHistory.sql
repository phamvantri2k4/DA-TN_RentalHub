-- Lưu ảnh chụp phản hồi để hội thoại mở lại vẫn hiển thị đúng danh sách đã trả về.
ALTER TABLE `AiSearchMessages`
    ADD COLUMN `SnapshotJson` MEDIUMTEXT NULL AFTER `ResultCount`;
