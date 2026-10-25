package rentalhub_be.services;

import java.util.List;
import org.springframework.data.domain.Pageable;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.dto.rooms.RoomSearchResponse;

public interface FavoriteRoomService {

    PageResponse<RoomSearchResponse> getFavoriteRooms(Long userId, Pageable pageable);

    List<Long> getFavoriteRoomIds(Long userId);

    void addFavoriteRoom(Long userId, Long roomId);

    void removeFavoriteRoom(Long userId, Long roomId);
}
