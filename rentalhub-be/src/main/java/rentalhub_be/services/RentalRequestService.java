package rentalhub_be.services;

import org.springframework.data.domain.Pageable;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.dto.rentalrequests.CreateRentalRequest;
import rentalhub_be.dto.rentalrequests.RentalRequestResponse;
import rentalhub_be.dto.rentalrequests.UpdateRentalRequestStatusRequest;

public interface RentalRequestService {

    RentalRequestResponse createRentalRequest(Long renterId, CreateRentalRequest request);

    PageResponse<RentalRequestResponse> getRentalRequests(
            Long userId, String role, String status, Long roomId, Pageable pageable);

    RentalRequestResponse updateRentalRequestStatus(
            Long ownerId, Long requestId, UpdateRentalRequestStatusRequest request);

    RentalRequestResponse confirmRental(Long ownerId, Long requestId);

    RentalRequestResponse cancelRentalRequest(Long renterId, Long requestId);

    /** Số yêu cầu PENDING cần chủ trọ xử lý (0 với người thuê), không phụ thuộc trạng thái đã đọc. */
    long countUnread(Long userId, String role);

    /** Đánh dấu tất cả yêu cầu chưa đọc của chủ trọ là đã đọc. */
    void markAllRead(Long userId, String role);
}
