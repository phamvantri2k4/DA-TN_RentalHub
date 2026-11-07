-- Tính năng "Yêu cầu trả phòng": người thuê (có tài khoản) gửi MOVE_OUT request
-- cho phòng đang thuê (hợp đồng ACTIVE); chủ trọ duyệt → hợp đồng TERMINATED +
-- EndedAt = thời điểm duyệt, phòng trả về AVAILABLE và tin đăng được phát hành lại
-- (tái sử dụng releaseRoomAfterContractCancelled).
-- Mở rộng CHECK loại yêu cầu để chấp nhận MOVE_OUT.
ALTER TABLE `RentalRequests`
    DROP CONSTRAINT `CK_RentalRequests_Type`;

ALTER TABLE `RentalRequests`
    ADD CONSTRAINT `CK_RentalRequests_Type` CHECK (`RequestType` IN ('RENT', 'VIEWING', 'MOVE_OUT'));
