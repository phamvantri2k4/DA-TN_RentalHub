-- Trước đây: mỗi yêu cầu thuê chỉ được gắn với đúng 1 hợp đồng duy nhất
-- (UQ_RentalContracts_RentalRequestId), kể cả khi hợp đồng đó đã bị huỷ.
-- Hệ quả: yêu cầu đã ACCEPTED có hợp đồng CANCELLED (ví dụ chủ trọ huỷ nhầm)
-- không bao giờ tạo lại hợp đồng được — yêu cầu kẹt vĩnh viễn, phòng không thuê lại được.
-- Sửa: chỉ chặn trùng với hợp đồng đang "hiện hành" (DRAFT/PENDING_SIGNATURE/ACTIVE).
-- Hợp đồng đã kết thúc (CANCELLED/COMPLETED/TERMINATED) không còn chiếm chỗ,
-- cho phép tạo hợp đồng mới cho cùng yêu cầu (giữ hợp đồng cũ làm lịch sử).
DELIMITER $$

ALTER TABLE `RentalContracts` DROP INDEX `UQ_RentalContracts_RentalRequestId`$$

ALTER TABLE `RentalContracts`
    ADD COLUMN `CurrentRequestId` BIGINT UNSIGNED
        GENERATED ALWAYS AS (
            CASE WHEN `Status` IN ('DRAFT', 'PENDING_SIGNATURE', 'ACTIVE')
                 THEN `RentalRequestId` ELSE NULL END
        ) STORED$$

ALTER TABLE `RentalContracts`
    ADD CONSTRAINT `UQ_RentalContracts_CurrentRequestId` UNIQUE (`CurrentRequestId`)$$

DELIMITER ;
