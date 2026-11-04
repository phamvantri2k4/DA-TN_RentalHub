-- Hóa đơn tháng theo hợp đồng dùng lại bảng `UtilityBills` đã có từ V1
-- (đã có kỳ thanh toán, hạn thanh toán, trạng thái và ràng buộc duy nhất
-- theo hợp đồng + kỳ). Bổ sung các khoản tiền được chốt tại thời điểm tạo
-- hóa đơn: tiền thuê theo hợp đồng và chi phí điện nước của phòng trong kỳ.
ALTER TABLE `UtilityBills`
    ADD COLUMN `RentAmount` DECIMAL(18, 2) NOT NULL DEFAULT 0.00 AFTER `Note`,
    ADD COLUMN `ElectricityAmount` DECIMAL(18, 2) NOT NULL DEFAULT 0.00 AFTER `RentAmount`,
    ADD COLUMN `WaterAmount` DECIMAL(18, 2) NOT NULL DEFAULT 0.00 AFTER `ElectricityAmount`,
    ADD COLUMN `TotalAmount` DECIMAL(18, 2) NOT NULL DEFAULT 0.00 AFTER `WaterAmount`,
    ADD CONSTRAINT `CK_UtilityBills_Amounts` CHECK (
        `RentAmount` >= 0
        AND `ElectricityAmount` >= 0
        AND `WaterAmount` >= 0
        AND `TotalAmount` >= 0
    );
