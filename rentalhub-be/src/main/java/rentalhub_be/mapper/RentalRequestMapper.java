package rentalhub_be.mapper;

import org.springframework.stereotype.Component;
import rentalhub_be.dto.rentalrequests.RentalRequestResponse;
import rentalhub_be.entities.RentalRequest;
import rentalhub_be.entities.Room;

@Component
public class RentalRequestMapper {

    public RentalRequestResponse toResponse(RentalRequest rentalRequest) {
        Room room = rentalRequest.getRoom();
        return new RentalRequestResponse(
                rentalRequest.getId(),
                room.getId(),
                room.getName(),
                room.getHostel().getName(),
                room.getHostel().getId(),
                rentalRequest.getRenter().getId(),
                rentalRequest.getRenter().getFullName(),
                rentalRequest.getRequestType(),
                rentalRequest.getStatus(),
                room.getStatus(),
                room.getPrice(),
                room.getDeposit(),
                rentalRequest.getNote(),
                rentalRequest.getSentAt(),
                rentalRequest.getUpdatedAt());
    }
}
