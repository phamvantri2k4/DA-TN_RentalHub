package rentalhub_be.services;

import java.util.List;
import rentalhub_be.dto.rooms.CreateRoomRequest;
import rentalhub_be.dto.rooms.RoomResponse;

public interface RoomService {

    RoomResponse createRoom(Long ownerId, CreateRoomRequest request);

    RoomResponse getMyRoom(Long ownerId, Long roomId);

    List<RoomResponse> getMyHostelRooms(Long ownerId, Long hostelId);
}
