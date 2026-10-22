package rentalhub_be.services;

import rentalhub_be.dto.rooms.CreateRoomRequest;
import rentalhub_be.dto.rooms.RoomResponse;

public interface RoomService {

    RoomResponse createRoom(Long ownerId, CreateRoomRequest request);
}
