package rentalhub_be.services;

import java.util.List;
import rentalhub_be.dto.rooms.CreateRoomRequest;
import rentalhub_be.dto.rooms.RoomResponse;
import rentalhub_be.dto.rooms.UpdateRoomRequest;
import rentalhub_be.dto.rooms.UpdateRoomStatusRequest;
import rentalhub_be.entities.Room;

public interface RoomService {

    RoomResponse createRoom(Long ownerId, CreateRoomRequest request);

    RoomResponse updateRoom(Long ownerId, Long roomId, UpdateRoomRequest request);

    RoomResponse getMyRoom(Long ownerId, Long roomId);

    List<RoomResponse> getMyHostelRooms(Long ownerId, Long hostelId);

    void deleteRoom(Long ownerId, Long roomId);

    RoomResponse updateRoomStatus(Long ownerId, Long roomId, UpdateRoomStatusRequest request);

    Room getOwnedRoom(Long ownerId, Long roomId, String forbiddenMessage);
}
