package rentalhub_be.mapper;

import org.springframework.stereotype.Component;
import rentalhub_be.dto.rooms.RoomResponse;
import rentalhub_be.entities.Room;

@Component
public class RoomMapper {

    public RoomResponse toResponse(Room room) {
        return new RoomResponse(
                room.getId(),
                room.getHostel().getId(),
                room.getHostel().getName(),
                room.getName(),
                room.getDescription(),
                room.getPrice(),
                room.getDeposit(),
                room.getArea(),
                room.getStatus(),
                room.getCreatedAt(),
                room.getUpdatedAt());
    }
}
