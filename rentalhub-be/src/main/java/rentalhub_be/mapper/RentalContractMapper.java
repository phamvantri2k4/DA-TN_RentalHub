package rentalhub_be.mapper;

import org.springframework.stereotype.Component;
import rentalhub_be.dto.contracts.RentalContractResponse;
import rentalhub_be.entities.RentalContract;
import rentalhub_be.entities.Room;
import rentalhub_be.entities.User;

@Component
public class RentalContractMapper {

    public RentalContractResponse toResponse(RentalContract contract) {
        Room room = contract.getRoom();
        User owner = contract.getOwner();
        User renter = contract.getRenter();
        return new RentalContractResponse(
                contract.getId(),
                contract.getRentalRequest().getId(),
                room.getId(),
                room.getName(),
                room.getHostel().getName(),
                room.getHostel().getAddress(),
                owner.getId(),
                owner.getFullName(),
                owner.getPhone(),
                owner.getEmail(),
                renter.getId(),
                renter.getFullName(),
                renter.getPhone(),
                renter.getEmail(),
                contract.getStartDate(),
                contract.getEndDate(),
                contract.getMonthlyPrice(),
                contract.getDeposit(),
                contract.getPaymentDueDay(),
                contract.getTerms(),
                contract.getStatus(),
                contract.getEndedAt(),
                contract.getCreatedAt(),
                contract.getUpdatedAt());
    }
}
