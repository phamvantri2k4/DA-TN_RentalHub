package rentalhub_be.services;

import org.springframework.data.domain.Pageable;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.dto.rentalrequests.CreateRentalRequest;
import rentalhub_be.dto.rentalrequests.RentalRequestResponse;

public interface RentalRequestService {

    RentalRequestResponse createRentalRequest(Long renterId, CreateRentalRequest request);

    PageResponse<RentalRequestResponse> getRentalRequests(
            Long userId, String role, String status, Pageable pageable);
}
