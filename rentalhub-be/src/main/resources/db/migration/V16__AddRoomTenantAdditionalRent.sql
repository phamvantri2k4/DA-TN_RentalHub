-- Move-in/Move-out: người ở chung được thêm vào giữa hợp đồng có thể phát sinh
-- phí phụ thu thỏa thuận (cộng vào giá thuê hợp đồng). Khi người đó chuyển đi,
-- khoản phụ thu này được trừ đúng ra khỏi giá thuê hiện tại.
ALTER TABLE `RoomTenantAssignments`
    ADD COLUMN `AdditionalRent` DECIMAL(18, 2) NULL AFTER `Note`,
    ADD CONSTRAINT `CK_RoomTenantAssignments_AdditionalRent`
        CHECK (`AdditionalRent` IS NULL OR `AdditionalRent` >= 0);
