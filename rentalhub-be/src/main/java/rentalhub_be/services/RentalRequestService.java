package rentalhub_be.services;

import rentalhub_be.dto.rentalrequests.CreateRentalRequest;
import rentalhub_be.dto.rentalrequests.RentalRequestResponse;

public interface RentalRequestService {

    RentalRequestResponse createRentalRequest(Long renterId, CreateRentalRequest request);
}
