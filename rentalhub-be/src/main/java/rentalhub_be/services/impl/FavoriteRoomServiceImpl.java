package rentalhub_be.services.impl;

import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.common.util.PageRequestUtils;
import rentalhub_be.dto.rooms.RoomSearchResponse;
import rentalhub_be.entities.FavoriteRoom;
import rentalhub_be.entities.Room;
import rentalhub_be.entities.User;
import rentalhub_be.mapper.RoomMapper;
import rentalhub_be.repository.FavoriteRoomRepository;
import rentalhub_be.repository.UserRepository;
import rentalhub_be.services.FavoriteRoomService;
import rentalhub_be.services.RoomService;

@Service
public class FavoriteRoomServiceImpl implements FavoriteRoomService {

    private static final int DEFAULT_PAGE_SIZE = 9;

    private final FavoriteRoomRepository favoriteRoomRepository;
    private final UserRepository userRepository;
    private final RoomService roomService;
    private final RoomMapper roomMapper;

    public FavoriteRoomServiceImpl(FavoriteRoomRepository favoriteRoomRepository,
            UserRepository userRepository, RoomService roomService, RoomMapper roomMapper) {
        this.favoriteRoomRepository = favoriteRoomRepository;
        this.userRepository = userRepository;
        this.roomService = roomService;
        this.roomMapper = roomMapper;
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<RoomSearchResponse> getFavoriteRooms(Long userId, Pageable pageable) {
        Pageable pageRequest = PageRequestUtils.sanitize(pageable, DEFAULT_PAGE_SIZE);
        Page<FavoriteRoom> favorites = favoriteRoomRepository.findByUser_Id(userId, pageRequest);

        return PageResponse.of(favorites.map(favorite -> roomMapper.toSearchResponse(favorite.getRoom())));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Long> getFavoriteRoomIds(Long userId) {
        return favoriteRoomRepository.findRoomIdsByUserId(userId);
    }

    @Override
    @Transactional
    public void addFavoriteRoom(Long userId, Long roomId) {
        if (favoriteRoomRepository.existsByUser_IdAndRoom_Id(userId, roomId)) {
            return;
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND,
                        "Không tìm thấy người dùng.", HttpStatus.NOT_FOUND));
        Room room = roomService.getPublicRoom(roomId);

        FavoriteRoom favorite = new FavoriteRoom();
        favorite.setUser(user);
        favorite.setRoom(room);
        favoriteRoomRepository.save(favorite);
    }

    @Override
    @Transactional
    public void removeFavoriteRoom(Long userId, Long roomId) {
        favoriteRoomRepository.findByUser_IdAndRoom_Id(userId, roomId)
                .ifPresent(favoriteRoomRepository::delete);
    }
}
