-- Tính năng lịch sử thuê phòng (Rental History):
-- Hợp đồng đã kết thúc (COMPLETED/TERMINATED/CANCELLED) được giữ nguyên dữ liệu
-- làm lịch sử thuê của phòng; phòng có thể cho thuê lại bằng hợp đồng mới.
-- Bổ sung cột thời điểm kết thúc và liên kết người ở với hợp đồng để truy vết.
ALTER TABLE `RentalContracts`
    ADD COLUMN `EndedAt` DATETIME(6) NULL,
    ADD CONSTRAINT `CK_RentalContracts_EndedRequiresEndedAt` CHECK (
        `Status` NOT IN ('COMPLETED', 'TERMINATED') OR `EndedAt` IS NOT NULL
    );

CREATE INDEX `IX_RentalContracts_Owner_Status_EndedAt`
    ON `RentalContracts` (`OwnerId`, `Status`, `EndedAt`);

ALTER TABLE `RoomTenantAssignments`
    ADD COLUMN `RentalContractId` BIGINT UNSIGNED NULL,
    ADD CONSTRAINT `FK_RoomTenantAssignments_RentalContracts_ContractId`
        FOREIGN KEY (`RentalContractId`) REFERENCES `RentalContracts` (`Id`) ON DELETE RESTRICT;
