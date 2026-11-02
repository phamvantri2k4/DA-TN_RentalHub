package rentalhub_be.services;

import rentalhub_be.dto.contracts.CreateContractRequest;
import rentalhub_be.dto.contracts.RentalContractResponse;

public interface RentalContractService {

    RentalContractResponse createContract(Long ownerId, CreateContractRequest request);

    RentalContractResponse getOrCreateByRentalRequest(Long userId, String role, Long requestId);
}
