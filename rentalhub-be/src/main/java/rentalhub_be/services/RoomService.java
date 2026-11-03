package rentalhub_be.services;

import java.util.List;
import org.springframework.data.domain.Pageable;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.common.specification.SearchRequest;
import rentalhub_be.dto.rooms.AssignTenantRequest;
import rentalhub_be.dto.rooms.CreateRoomRequest;
import rentalhub_be.dto.rooms.RoomResponse;
import rentalhub_be.dto.rooms.RoomSearchResponse;
import rentalhub_be.dto.rooms.RoomTenantResponse;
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

    RoomTenantResponse getRoomTenant(Long ownerId, Long roomId);

    RoomTenantResponse assignTenant(Long ownerId, Long roomId, AssignTenantRequest request);

    void removeTenant(Long ownerId, Long roomId, Long tenantAssignmentId);

    Room getOwnedRoom(Long ownerId, Long roomId, String forbiddenMessage);

    PageResponse<RoomSearchResponse> searchRooms(SearchRequest request, Pageable pageable);

    PageResponse<RoomResponse> searchHostelRooms(Long ownerId, Long hostelId, SearchRequest request, Pageable pageable);

    Room getPublicRoom(Long roomId);

    /**
     * Giải phóng phòng về trạng thái trống khi hợp đồng bị huỷ trước khi kích hoạt.
     * Phòng chỉ được giải phóng khi không còn hợp đồng nào đang hiệu lực và bài đăng
     * đang ở trạng thái RENTED sẽ được đăng lại.
     */
    void releaseRoomAfterContractCancelled(Long roomId);
}
