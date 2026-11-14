package rentalhub_be.services;

import java.util.List;
import org.springframework.data.domain.Pageable;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.common.specification.SearchRequest;
import rentalhub_be.dto.rooms.AssignTenantRequest;
import rentalhub_be.dto.rooms.CreateRoomRequest;
import rentalhub_be.dto.rooms.MoveOutTenantRequest;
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

    /**
     * Số người đang thuê phòng: người thuê chính (hợp đồng hiện hành) cộng
     * các người ở chung còn ACTIVE — dùng để tính tiền nước theo đầu người.
     */
    int countActiveRoomTenants(Long roomId);

    /** Checks room visibility without exposing RoomRepository across modules. */
    boolean existsById(Long roomId);

    /**
     * Move-in: thêm người ở mới vào phòng đang có hợp đồng hiệu lực.
     * Phí phụ thu (nếu có) được cộng vào giá thuê hiện tại của hợp đồng.
     */
    RoomTenantResponse assignTenant(Long ownerId, Long roomId, AssignTenantRequest request);

    /**
     * Move-out: ghi nhận người ở chung chuyển đi. Người có phụ thu thì trừ đúng
     * khoản phụ thu khỏi giá thuê hợp đồng; người không có phụ thu chỉ cập
     * nhật trạng thái lưu trú. Hợp đồng không kết thúc.
     */
    RoomTenantResponse moveOutTenant(Long ownerId, Long roomId, Long tenantAssignmentId,
            MoveOutTenantRequest request);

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
