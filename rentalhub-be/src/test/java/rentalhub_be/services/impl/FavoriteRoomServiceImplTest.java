package rentalhub_be.services.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.dto.rooms.RoomSearchResponse;
import rentalhub_be.entities.FavoriteRoom;
import rentalhub_be.entities.Room;
import rentalhub_be.entities.User;
import rentalhub_be.mapper.RoomMapper;
import rentalhub_be.repository.FavoriteRoomRepository;
import rentalhub_be.repository.UserRepository;
import rentalhub_be.services.RoomService;

class FavoriteRoomServiceImplTest {

    private static final Long USER_ID = 3L;
    private static final Long ROOM_ID = 9L;

    private FavoriteRoomRepository favoriteRoomRepository;
    private UserRepository userRepository;
    private RoomService roomService;
    private RoomMapper roomMapper;
    private FavoriteRoomServiceImpl favoriteRoomService;
    private User user;
    private Room room;

    @BeforeEach
    void setUp() {
        favoriteRoomRepository = mock(FavoriteRoomRepository.class);
        userRepository = mock(UserRepository.class);
        roomService = mock(RoomService.class);
        roomMapper = mock(RoomMapper.class);
        favoriteRoomService = new FavoriteRoomServiceImpl(
                favoriteRoomRepository, userRepository, roomService, roomMapper);

        user = new User();
        user.setId(USER_ID);

        room = new Room();
        room.setId(ROOM_ID);
    }

    @Test
    void getFavoriteRooms_returnsMappedPageWithDefaultFavoriteSort() {
        FavoriteRoom favorite = favorite(room);
        RoomSearchResponse expected = roomSearchResponse();

        when(favoriteRoomRepository.findByUser_Id(eq(USER_ID), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(favorite), PageRequest.of(1, 9), 10));
        when(roomMapper.toSearchResponse(room)).thenReturn(expected);

        PageResponse<RoomSearchResponse> result = favoriteRoomService.getFavoriteRooms(
                USER_ID, PageRequest.of(1, 9));

        assertEquals(List.of(expected), result.content());
        assertEquals(1, result.page());
        assertEquals(9, result.size());
        assertEquals(10, result.totalElements());
        assertEquals(2, result.totalPages());

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(favoriteRoomRepository).findByUser_Id(eq(USER_ID), captor.capture());
        assertEquals(1, captor.getValue().getPageNumber());
        assertEquals(9, captor.getValue().getPageSize());
        assertEquals(Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")),
                captor.getValue().getSort());
    }

    @Test
    void getFavoriteRooms_usesDefaultPageSizeWhenPageableSizeIsMissing() {
        Pageable pageable = mock(Pageable.class);
        when(pageable.getPageNumber()).thenReturn(0);
        when(pageable.getPageSize()).thenReturn(0);
        when(favoriteRoomRepository.findByUser_Id(eq(USER_ID), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        favoriteRoomService.getFavoriteRooms(USER_ID, pageable);

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(favoriteRoomRepository).findByUser_Id(eq(USER_ID), captor.capture());
        assertEquals(9, captor.getValue().getPageSize());
    }

    @Test
    void getFavoriteRoomIds_returnsRepositoryOrder() {
        when(favoriteRoomRepository.findRoomIdsByUserId(USER_ID)).thenReturn(List.of(12L, 9L));

        List<Long> result = favoriteRoomService.getFavoriteRoomIds(USER_ID);

        assertEquals(List.of(12L, 9L), result);
    }

    @Test
    void addFavoriteRoom_savesFavoriteForPublicRoom() {
        when(favoriteRoomRepository.existsByUser_IdAndRoom_Id(USER_ID, ROOM_ID)).thenReturn(false);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(roomService.getPublicRoom(ROOM_ID)).thenReturn(room);

        favoriteRoomService.addFavoriteRoom(USER_ID, ROOM_ID);

        ArgumentCaptor<FavoriteRoom> captor = ArgumentCaptor.forClass(FavoriteRoom.class);
        verify(favoriteRoomRepository).save(captor.capture());
        FavoriteRoom saved = captor.getValue();
        assertSame(user, saved.getUser());
        assertSame(room, saved.getRoom());
    }

    @Test
    void addFavoriteRoom_isIdempotentWhenRoomIsAlreadyFavorited() {
        when(favoriteRoomRepository.existsByUser_IdAndRoom_Id(USER_ID, ROOM_ID)).thenReturn(true);

        favoriteRoomService.addFavoriteRoom(USER_ID, ROOM_ID);

        verifyNoInteractions(userRepository, roomService);
        verify(favoriteRoomRepository, never()).save(any(FavoriteRoom.class));
    }

    @Test
    void addFavoriteRoom_rejectsMissingUser() {
        when(favoriteRoomRepository.existsByUser_IdAndRoom_Id(USER_ID, ROOM_ID)).thenReturn(false);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.empty());

        AppException exception = assertThrows(AppException.class,
                () -> favoriteRoomService.addFavoriteRoom(USER_ID, ROOM_ID));

        assertEquals(ErrorCode.USER_NOT_FOUND, exception.getErrorCode());
        assertEquals(HttpStatus.NOT_FOUND, exception.getHttpStatus());
        verifyNoInteractions(roomService);
        verify(favoriteRoomRepository, never()).save(any(FavoriteRoom.class));
    }

    @Test
    void addFavoriteRoom_rejectsRoomOutsidePublicSearch() {
        when(favoriteRoomRepository.existsByUser_IdAndRoom_Id(USER_ID, ROOM_ID)).thenReturn(false);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(roomService.getPublicRoom(ROOM_ID))
                .thenThrow(new AppException(ErrorCode.ROOM_NOT_FOUND,
                        "Không tìm thấy phòng.", HttpStatus.NOT_FOUND));

        AppException exception = assertThrows(AppException.class,
                () -> favoriteRoomService.addFavoriteRoom(USER_ID, ROOM_ID));

        assertEquals(ErrorCode.ROOM_NOT_FOUND, exception.getErrorCode());
        assertEquals(HttpStatus.NOT_FOUND, exception.getHttpStatus());
        verify(favoriteRoomRepository, never()).save(any(FavoriteRoom.class));
    }

    @Test
    void removeFavoriteRoom_deletesExistingFavorite() {
        FavoriteRoom favorite = favorite(room);
        when(favoriteRoomRepository.findByUser_IdAndRoom_Id(USER_ID, ROOM_ID))
                .thenReturn(Optional.of(favorite));

        favoriteRoomService.removeFavoriteRoom(USER_ID, ROOM_ID);

        verify(favoriteRoomRepository).delete(favorite);
    }

    @Test
    void removeFavoriteRoom_isNoOpWhenRoomIsNotFavorited() {
        when(favoriteRoomRepository.findByUser_IdAndRoom_Id(USER_ID, ROOM_ID))
                .thenReturn(Optional.empty());

        favoriteRoomService.removeFavoriteRoom(USER_ID, ROOM_ID);

        verify(favoriteRoomRepository, never()).delete(any(FavoriteRoom.class));
    }

    private FavoriteRoom favorite(Room room) {
        FavoriteRoom favorite = new FavoriteRoom();
        favorite.setUser(user);
        favorite.setRoom(room);
        return favorite;
    }

    private RoomSearchResponse roomSearchResponse() {
        return new RoomSearchResponse(
                ROOM_ID,
                5L,
                "Nhà trọ An",
                "1 Lê Lợi",
                "Phường Bến Nghé",
                "TP. Hồ Chí Minh",
                new BigDecimal("10.7769"),
                new BigDecimal("106.7009"),
                7L,
                "Phòng 101",
                "Phòng thoáng mát",
                new BigDecimal("2000000"),
                new BigDecimal("1000000"),
                new BigDecimal("18.5"),
                "AVAILABLE",
                LocalDateTime.now(),
                null);
    }
}
