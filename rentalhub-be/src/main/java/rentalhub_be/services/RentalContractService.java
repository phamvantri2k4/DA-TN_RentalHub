package rentalhub_be.services;

import rentalhub_be.dto.contracts.CreateContractRequest;
import rentalhub_be.dto.contracts.RentalContractResponse;
import rentalhub_be.dto.contracts.UpdateContractRequest;
import rentalhub_be.dto.contracts.UpdateContractStatusRequest;

public interface RentalContractService {

    RentalContractResponse createContract(Long ownerId, CreateContractRequest request);

    RentalContractResponse getOrCreateByRentalRequest(Long userId, String role, Long requestId);

    RentalContractResponse updateContract(Long ownerId, Long contractId, UpdateContractRequest request);

    RentalContractResponse updateContractStatus(
            Long ownerId, Long contractId, UpdateContractStatusRequest request);
}
