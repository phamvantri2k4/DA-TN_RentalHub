package rentalhub_be.services;

import org.springframework.data.domain.Pageable;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.dto.rentalrequests.CreateRentalRequest;
import rentalhub_be.dto.rentalrequests.RentalRequestPendingSummary;
import rentalhub_be.dto.rentalrequests.RentalRequestResponse;
import rentalhub_be.dto.rentalrequests.RentalRequestTypeSummary;
import rentalhub_be.dto.rentalrequests.UpdateRentalRequestStatusRequest;

public interface RentalRequestService {

    RentalRequestResponse createRentalRequest(Long renterId, CreateRentalRequest request);

    PageResponse<RentalRequestResponse> getRentalRequests(
            Long userId, String role, String status, String requestType, Long roomId,
            Pageable pageable);

    /** Số yêu cầu theo từng loại trong phạm vi đang xem (tab phân loại). */
    RentalRequestTypeSummary getTypeSummary(
            Long userId, String role, String status, Long roomId);

    RentalRequestResponse updateRentalRequestStatus(
            Long ownerId, Long requestId, UpdateRentalRequestStatusRequest request);

    RentalRequestResponse confirmRental(Long ownerId, Long requestId);

    RentalRequestResponse cancelRentalRequest(Long renterId, Long requestId);

    /** Số yêu cầu PENDING cần xử lý: chủ trọ nhận được, người thuê đã gửi. */
    long countUnread(Long userId, String role);

    /** Số yêu cầu PENDING hiện tại: tổng và riêng yêu cầu trả trọ (badge điều hướng). */
    RentalRequestPendingSummary getPendingSummary(Long userId, String role);

    /** Đánh dấu tất cả yêu cầu chưa đọc của chủ trọ là đã đọc. */
    void markAllRead(Long userId, String role);
}
