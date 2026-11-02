package rentalhub_be.services.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import rentalhub_be.common.constant.HostelStatus;
import rentalhub_be.common.constant.PostStatus;
import rentalhub_be.common.constant.RentalContractStatus;
import rentalhub_be.common.constant.RoomStatus;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.common.specification.FilterCriteria;
import rentalhub_be.common.specification.FilterOperation;
import rentalhub_be.common.specification.SearchRequest;
import rentalhub_be.common.specification.SortCriteria;
import rentalhub_be.dto.rooms.CreateRoomRequest;
import rentalhub_be.dto.rooms.RoomResponse;
import rentalhub_be.dto.rooms.RoomSearchResponse;
import rentalhub_be.dto.rooms.RoomTenantResponse;
import rentalhub_be.dto.rooms.UpdateRoomRequest;
import rentalhub_be.dto.rooms.UpdateRoomStatusRequest;
import rentalhub_be.entities.Hostel;
import rentalhub_be.entities.Post;
import rentalhub_be.entities.RentalContract;
import rentalhub_be.entities.RentalRequest;
import rentalhub_be.entities.Room;
import rentalhub_be.entities.RoomImage;
import rentalhub_be.entities.User;
import rentalhub_be.mapper.RoomMapper;
import rentalhub_be.repository.HostelRepository;
import rentalhub_be.repository.PostRepository;
import rentalhub_be.repository.RentalContractRepository;
import rentalhub_be.repository.RoomImageRepository;
import rentalhub_be.repository.RoomRepository;
import rentalhub_be.services.RoomImageStorageService;

class RoomServiceImplTest {

    private static final Long OWNER_ID = 1L;
    private static final Long HOSTEL_ID = 5L;
    private static final Long ROOM_ID = 9L;

    private RoomRepository roomRepository;
    private HostelRepository hostelRepository;
    private RoomMapper roomMapper;
    private RoomImageRepository roomImageRepository;
    private RoomImageStorageService roomImageStorageService;
    private PostRepository postRepository;
    private RentalContractRepository rentalContractRepository;
    private RoomServiceImpl roomService;

    @BeforeEach
    void setUp() {
        roomRepository = mock(RoomRepository.class);
        hostelRepository = mock(HostelRepository.class);
        roomMapper = mock(RoomMapper.class);
        roomImageRepository = mock(RoomImageRepository.class);
        roomImageStorageService = mock(RoomImageStorageService.class);
        postRepository = mock(PostRepository.class);
        rentalContractRepository = mock(RentalContractRepository.class);
        roomService = new RoomServiceImpl(roomRepository, hostelRepository, roomMapper,
                roomImageRepository, roomImageStorageService, postRepository,
                rentalContractRepository);
    }

    @Test
    void createRoom_createsAvailableRoomInHostel() {
        User owner = owner();
        Hostel hostel = hostel(owner);
        CreateRoomRequest request = new CreateRoomRequest(
                HOSTEL_ID,
                " Phòng 101 ",
                " Phòng thoáng mát ",
                new BigDecimal("2000000"),
                new BigDecimal("1000000"),
                new BigDecimal("18.5"));
        RoomResponse expected = new RoomResponse(
                ROOM_ID,
                HOSTEL_ID,
                "Nhà trọ An",
                "Phòng 101",
                "Phòng thoáng mát",
                new BigDecimal("2000000"),
                new BigDecimal("1000000"),
                new BigDecimal("18.5"),
                RoomStatus.AVAILABLE,
                LocalDateTime.now(),
                null);

        when(hostelRepository.findById(HOSTEL_ID)).thenReturn(Optional.of(hostel));
        when(roomRepository.existsByHostel_IdAndName(HOSTEL_ID, "Phòng 101")).thenReturn(false);
        when(roomRepository.saveAndFlush(any(Room.class))).thenAnswer(invocation -> {
            Room saved = invocation.getArgument(0);
            saved.setId(ROOM_ID);
            return saved;
        });
        when(roomMapper.toResponse(any(Room.class))).thenReturn(expected);

        RoomResponse result = roomService.createRoom(OWNER_ID, request);

        assertSame(expected, result);
        ArgumentCaptor<Room> captor = ArgumentCaptor.forClass(Room.class);
        verify(roomRepository).saveAndFlush(captor.capture());
        Room saved = captor.getValue();
        assertSame(hostel, saved.getHostel());
        assertEquals("Phòng 101", saved.getName());
        assertEquals("Phòng thoáng mát", saved.getDescription());
        assertEquals(new BigDecimal("2000000"), saved.getPrice());
        assertEquals(new BigDecimal("1000000"), saved.getDeposit());
        assertEquals(new BigDecimal("18.5"), saved.getArea());
        assertEquals(RoomStatus.AVAILABLE, saved.getStatus());
    }

    @Test
    void createRoom_usesZeroDepositWhenAbsent() {
        User owner = owner();
        Hostel hostel = hostel(owner);
        CreateRoomRequest request = new CreateRoomRequest(
                HOSTEL_ID,
                "Phòng 102",
                null,
                new BigDecimal("1500000"),
                null,
                null);

        when(hostelRepository.findById(HOSTEL_ID)).thenReturn(Optional.of(hostel));
        when(roomRepository.existsByHostel_IdAndName(HOSTEL_ID, "Phòng 102")).thenReturn(false);
        when(roomRepository.saveAndFlush(any(Room.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(roomMapper.toResponse(any(Room.class))).thenReturn(null);

        roomService.createRoom(OWNER_ID, request);

        ArgumentCaptor<Room> captor = ArgumentCaptor.forClass(Room.class);
        verify(roomRepository).saveAndFlush(captor.capture());
        assertEquals(BigDecimal.ZERO, captor.getValue().getDeposit());
        assertNull(captor.getValue().getArea());
        assertNull(captor.getValue().getDescription());
    }

    @Test
    void createRoom_rejectsDuplicateName() {
        User owner = owner();
        Hostel hostel = hostel(owner);
        CreateRoomRequest request = new CreateRoomRequest(
                HOSTEL_ID,
                "Phòng 101",
                null,
                new BigDecimal("2000000"),
                null,
                null);

        when(hostelRepository.findById(HOSTEL_ID)).thenReturn(Optional.of(hostel));
        when(roomRepository.existsByHostel_IdAndName(HOSTEL_ID, "Phòng 101")).thenReturn(true);

        AppException exception = assertThrows(AppException.class,
                () -> roomService.createRoom(OWNER_ID, request));

        assertEquals(ErrorCode.ROOM_NAME_EXISTS, exception.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, exception.getHttpStatus());
        verify(roomRepository, never()).saveAndFlush(any(Room.class));
        verifyNoInteractions(roomMapper);
    }

    @Test
    void createRoom_mapsUniqueConstraintViolationToConflict() {
        User owner = owner();
        Hostel hostel = hostel(owner);
        CreateRoomRequest request = new CreateRoomRequest(
                HOSTEL_ID,
                "Phòng 101",
                null,
                new BigDecimal("2000000"),
                null,
                null);

        when(hostelRepository.findById(HOSTEL_ID)).thenReturn(Optional.of(hostel));
        when(roomRepository.existsByHostel_IdAndName(HOSTEL_ID, "Phòng 101")).thenReturn(false);
        when(roomRepository.saveAndFlush(any(Room.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate name"));

        AppException exception = assertThrows(AppException.class,
                () -> roomService.createRoom(OWNER_ID, request));

        assertEquals(ErrorCode.ROOM_NAME_EXISTS, exception.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, exception.getHttpStatus());
        verifyNoInteractions(roomMapper);
    }

    @Test
    void createRoom_rejectsUnknownHostel() {
        CreateRoomRequest request = new CreateRoomRequest(
                HOSTEL_ID,
                "Phòng 101",
                null,
                new BigDecimal("2000000"),
                null,
                null);

        when(hostelRepository.findById(HOSTEL_ID)).thenReturn(Optional.empty());

        AppException exception = assertThrows(AppException.class,
                () -> roomService.createRoom(OWNER_ID, request));

        assertEquals(ErrorCode.HOSTEL_NOT_FOUND, exception.getErrorCode());
        assertEquals(HttpStatus.NOT_FOUND, exception.getHttpStatus());
        verify(roomRepository, never()).saveAndFlush(any(Room.class));
    }

    @Test
    void createRoom_rejectsOtherOwner() {
        User otherOwner = owner();
        otherOwner.setId(OWNER_ID + 1);
        Hostel hostel = hostel(otherOwner);
        CreateRoomRequest request = new CreateRoomRequest(
                HOSTEL_ID,
                "Phòng 101",
                null,
                new BigDecimal("2000000"),
                null,
                null);

        when(hostelRepository.findById(HOSTEL_ID)).thenReturn(Optional.of(hostel));

        AppException exception = assertThrows(AppException.class,
                () -> roomService.createRoom(OWNER_ID, request));

        assertEquals(ErrorCode.AUTH_FORBIDDEN, exception.getErrorCode());
        assertEquals(HttpStatus.FORBIDDEN, exception.getHttpStatus());
        verify(roomRepository, never()).saveAndFlush(any(Room.class));
        verifyNoInteractions(roomMapper);
    }

    @Test
    void updateRoom_updatesOwnedRoomFieldsAndTimestamp() {
        Hostel hostel = hostel(owner());
        Room room = room(hostel);
        UpdateRoomRequest request = new UpdateRoomRequest(
                " Phòng 202 ",
                " Phòng mới sửa ",
                new BigDecimal("2500000"),
                new BigDecimal("1500000"),
                new BigDecimal("20.5"));
        RoomResponse expected = new RoomResponse(
                ROOM_ID,
                HOSTEL_ID,
                "Nhà trọ An",
                "Phòng 202",
                "Phòng mới sửa",
                new BigDecimal("2500000"),
                new BigDecimal("1500000"),
                new BigDecimal("20.5"),
                RoomStatus.AVAILABLE,
                room.getCreatedAt(),
                LocalDateTime.now());

        when(roomRepository.findById(ROOM_ID)).thenReturn(Optional.of(room));
        when(roomRepository.existsByHostel_IdAndNameAndIdNot(HOSTEL_ID, "Phòng 202", ROOM_ID))
                .thenReturn(false);
        when(roomRepository.saveAndFlush(room)).thenReturn(room);
        when(roomMapper.toResponse(room)).thenReturn(expected);

        RoomResponse result = roomService.updateRoom(OWNER_ID, ROOM_ID, request);

        assertSame(expected, result);
        assertEquals("Phòng 202", room.getName());
        assertEquals("Phòng mới sửa", room.getDescription());
        assertEquals(new BigDecimal("2500000"), room.getPrice());
        assertEquals(new BigDecimal("1500000"), room.getDeposit());
        assertEquals(new BigDecimal("20.5"), room.getArea());
        assertEquals(RoomStatus.AVAILABLE, room.getStatus());
        assertNotNull(room.getUpdatedAt());
        verify(roomRepository).existsByHostel_IdAndNameAndIdNot(HOSTEL_ID, "Phòng 202", ROOM_ID);
        verify(roomRepository).saveAndFlush(room);
    }

    @Test
    void updateRoom_clearsOptionalFieldsAndUsesZeroDepositWhenAbsent() {
        Hostel hostel = hostel(owner());
        Room room = room(hostel);
        UpdateRoomRequest request = new UpdateRoomRequest(
                "Phòng 202",
                null,
                new BigDecimal("2500000"),
                null,
                null);

        when(roomRepository.findById(ROOM_ID)).thenReturn(Optional.of(room));
        when(roomRepository.existsByHostel_IdAndNameAndIdNot(HOSTEL_ID, "Phòng 202", ROOM_ID))
                .thenReturn(false);
        when(roomRepository.saveAndFlush(room)).thenReturn(room);
        when(roomMapper.toResponse(room)).thenReturn(null);

        roomService.updateRoom(OWNER_ID, ROOM_ID, request);

        assertNull(room.getDescription());
        assertEquals(BigDecimal.ZERO, room.getDeposit());
        assertNull(room.getArea());
    }

    @Test
    void updateRoom_rejectsDuplicateNameInSameHostel() {
        Hostel hostel = hostel(owner());
        Room room = room(hostel);
        UpdateRoomRequest request = new UpdateRoomRequest(
                "Phòng 202",
                null,
                new BigDecimal("2500000"),
                null,
                null);

        when(roomRepository.findById(ROOM_ID)).thenReturn(Optional.of(room));
        when(roomRepository.existsByHostel_IdAndNameAndIdNot(HOSTEL_ID, "Phòng 202", ROOM_ID))
                .thenReturn(true);

        AppException exception = assertThrows(AppException.class,
                () -> roomService.updateRoom(OWNER_ID, ROOM_ID, request));

        assertEquals(ErrorCode.ROOM_NAME_EXISTS, exception.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, exception.getHttpStatus());
        verify(roomRepository, never()).saveAndFlush(any(Room.class));
        verifyNoInteractions(roomMapper);
    }

    @Test
    void updateRoom_mapsUniqueConstraintViolationToConflict() {
        Hostel hostel = hostel(owner());
        Room room = room(hostel);
        UpdateRoomRequest request = new UpdateRoomRequest(
                "Phòng 202",
                null,
                new BigDecimal("2500000"),
                null,
                null);

        when(roomRepository.findById(ROOM_ID)).thenReturn(Optional.of(room));
        when(roomRepository.existsByHostel_IdAndNameAndIdNot(HOSTEL_ID, "Phòng 202", ROOM_ID))
                .thenReturn(false);
        when(roomRepository.saveAndFlush(room))
                .thenThrow(new DataIntegrityViolationException("duplicate name"));

        AppException exception = assertThrows(AppException.class,
                () -> roomService.updateRoom(OWNER_ID, ROOM_ID, request));

        assertEquals(ErrorCode.ROOM_NAME_EXISTS, exception.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, exception.getHttpStatus());
        verifyNoInteractions(roomMapper);
    }

    @Test
    void updateRoom_rejectsUnknownRoom() {
        UpdateRoomRequest request = new UpdateRoomRequest(
                "Phòng 202",
                null,
                new BigDecimal("2500000"),
                null,
                null);

        when(roomRepository.findById(ROOM_ID)).thenReturn(Optional.empty());

        AppException exception = assertThrows(AppException.class,
                () -> roomService.updateRoom(OWNER_ID, ROOM_ID, request));

        assertEquals(ErrorCode.ROOM_NOT_FOUND, exception.getErrorCode());
        assertEquals(HttpStatus.NOT_FOUND, exception.getHttpStatus());
        verify(roomRepository, never()).saveAndFlush(any(Room.class));
        verifyNoInteractions(roomMapper);
    }

    @Test
    void updateRoom_rejectsOtherOwner() {
        User otherOwner = owner();
        otherOwner.setId(OWNER_ID + 1);
        Room room = room(hostel(otherOwner));
        UpdateRoomRequest request = new UpdateRoomRequest(
                "Phòng 202",
                null,
                new BigDecimal("2500000"),
                null,
                null);

        when(roomRepository.findById(ROOM_ID)).thenReturn(Optional.of(room));

        AppException exception = assertThrows(AppException.class,
                () -> roomService.updateRoom(OWNER_ID, ROOM_ID, request));

        assertEquals(ErrorCode.AUTH_FORBIDDEN, exception.getErrorCode());
        assertEquals(HttpStatus.FORBIDDEN, exception.getHttpStatus());
        verify(roomRepository, never()).existsByHostel_IdAndNameAndIdNot(any(), any(), any());
        verify(roomRepository, never()).saveAndFlush(any(Room.class));
        verifyNoInteractions(roomMapper);
    }

    @Test
    void getMyRoom_returnsOwnedRoom() {
        Hostel hostel = hostel(owner());
        Room room = room(hostel);
        RoomResponse expected = roomResponse();

        when(roomRepository.findById(ROOM_ID)).thenReturn(Optional.of(room));
        when(roomMapper.toResponse(room)).thenReturn(expected);

        RoomResponse result = roomService.getMyRoom(OWNER_ID, ROOM_ID);

        assertSame(expected, result);
        verify(roomMapper).toResponse(room);
    }

    @Test
    void getMyRoom_rejectsUnknownRoom() {
        when(roomRepository.findById(ROOM_ID)).thenReturn(Optional.empty());

        AppException exception = assertThrows(AppException.class,
                () -> roomService.getMyRoom(OWNER_ID, ROOM_ID));

        assertEquals(ErrorCode.ROOM_NOT_FOUND, exception.getErrorCode());
        assertEquals(HttpStatus.NOT_FOUND, exception.getHttpStatus());
        verifyNoInteractions(roomMapper);
    }

    @Test
    void getMyRoom_rejectsOtherOwner() {
        User otherOwner = owner();
        otherOwner.setId(OWNER_ID + 1);
        Room room = room(hostel(otherOwner));

        when(roomRepository.findById(ROOM_ID)).thenReturn(Optional.of(room));

        AppException exception = assertThrows(AppException.class,
                () -> roomService.getMyRoom(OWNER_ID, ROOM_ID));

        assertEquals(ErrorCode.AUTH_FORBIDDEN, exception.getErrorCode());
        assertEquals(HttpStatus.FORBIDDEN, exception.getHttpStatus());
        verifyNoInteractions(roomMapper);
    }

    @Test
    void getMyHostelRooms_returnsRoomsForOwnedHostel() {
        Hostel hostel = hostel(owner());
        Room room = room(hostel);
        RoomResponse expected = roomResponse();

        when(hostelRepository.findById(HOSTEL_ID)).thenReturn(Optional.of(hostel));
        when(roomRepository.findByHostel_IdOrderByCreatedAtAscIdAsc(HOSTEL_ID))
                .thenReturn(List.of(room));
        when(roomMapper.toResponse(room)).thenReturn(expected);

        List<RoomResponse> result = roomService.getMyHostelRooms(OWNER_ID, HOSTEL_ID);

        assertEquals(List.of(expected), result);
    }

    @Test
    void getMyHostelRooms_returnsEmptyListWhenHostelHasNoRooms() {
        Hostel hostel = hostel(owner());

        when(hostelRepository.findById(HOSTEL_ID)).thenReturn(Optional.of(hostel));
        when(roomRepository.findByHostel_IdOrderByCreatedAtAscIdAsc(HOSTEL_ID))
                .thenReturn(List.of());

        List<RoomResponse> result = roomService.getMyHostelRooms(OWNER_ID, HOSTEL_ID);

        assertEquals(List.of(), result);
        verifyNoInteractions(roomMapper);
    }

    @Test
    void getMyHostelRooms_rejectsUnknownHostel() {
        when(hostelRepository.findById(HOSTEL_ID)).thenReturn(Optional.empty());

        AppException exception = assertThrows(AppException.class,
                () -> roomService.getMyHostelRooms(OWNER_ID, HOSTEL_ID));

        assertEquals(ErrorCode.HOSTEL_NOT_FOUND, exception.getErrorCode());
        assertEquals(HttpStatus.NOT_FOUND, exception.getHttpStatus());
        verifyNoInteractions(roomRepository, roomMapper);
    }

    @Test
    void getMyHostelRooms_rejectsOtherOwner() {
        User otherOwner = owner();
        otherOwner.setId(OWNER_ID + 1);

        when(hostelRepository.findById(HOSTEL_ID)).thenReturn(Optional.of(hostel(otherOwner)));

        AppException exception = assertThrows(AppException.class,
                () -> roomService.getMyHostelRooms(OWNER_ID, HOSTEL_ID));

        assertEquals(ErrorCode.AUTH_FORBIDDEN, exception.getErrorCode());
        assertEquals(HttpStatus.FORBIDDEN, exception.getHttpStatus());
        verifyNoInteractions(roomRepository, roomMapper);
    }

    @Test
    void deleteRoom_deletesOwnedRoom() {
        Room room = room(hostel(owner()));
        when(roomRepository.findById(ROOM_ID)).thenReturn(Optional.of(room));

        roomService.deleteRoom(OWNER_ID, ROOM_ID);

        verify(roomRepository).delete(room);
        verify(roomRepository).flush();
        verifyNoInteractions(roomMapper);
    }

    @Test
    void deleteRoom_rejectsUnknownRoom() {
        when(roomRepository.findById(ROOM_ID)).thenReturn(Optional.empty());

        AppException exception = assertThrows(AppException.class,
                () -> roomService.deleteRoom(OWNER_ID, ROOM_ID));

        assertEquals(ErrorCode.ROOM_NOT_FOUND, exception.getErrorCode());
        assertEquals(HttpStatus.NOT_FOUND, exception.getHttpStatus());
        verify(roomRepository, never()).delete(any(Room.class));
        verify(roomRepository, never()).flush();
    }

    @Test
    void deleteRoom_rejectsOtherOwner() {
        User otherOwner = owner();
        otherOwner.setId(OWNER_ID + 1);
        Room room = room(hostel(otherOwner));

        when(roomRepository.findById(ROOM_ID)).thenReturn(Optional.of(room));

        AppException exception = assertThrows(AppException.class,
                () -> roomService.deleteRoom(OWNER_ID, ROOM_ID));

        assertEquals(ErrorCode.AUTH_FORBIDDEN, exception.getErrorCode());
        assertEquals(HttpStatus.FORBIDDEN, exception.getHttpStatus());
        verify(roomRepository, never()).delete(any(Room.class));
        verify(roomRepository, never()).flush();
        verifyNoInteractions(roomMapper);
    }

    @Test
    void deleteRoom_mapsConstraintViolationToConflict() {
        Room room = room(hostel(owner()));
        when(roomRepository.findById(ROOM_ID)).thenReturn(Optional.of(room));
        org.mockito.Mockito.doThrow(new DataIntegrityViolationException("fk restrict"))
                .when(roomRepository).flush();

        AppException exception = assertThrows(AppException.class,
                () -> roomService.deleteRoom(OWNER_ID, ROOM_ID));

        assertEquals(ErrorCode.ROOM_DELETE_CONFLICT, exception.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, exception.getHttpStatus());
        verify(roomRepository).delete(room);
        verify(roomRepository).flush();
        verifyNoInteractions(roomMapper);
    }

    @Test
    void updateRoomStatus_updatesOwnedRoomStatusAndTimestamp() {
        Room room = room(hostel(owner()));
        UpdateRoomStatusRequest request = new UpdateRoomStatusRequest(RoomStatus.UNAVAILABLE);
        RoomResponse expected = roomResponse();

        when(roomRepository.findById(ROOM_ID)).thenReturn(Optional.of(room));
        when(roomRepository.countActiveContractsByRoomId(ROOM_ID)).thenReturn(0L);
        when(roomRepository.saveAndFlush(room)).thenReturn(room);
        when(roomMapper.toResponse(room)).thenReturn(expected);

        RoomResponse result = roomService.updateRoomStatus(OWNER_ID, ROOM_ID, request);

        assertSame(expected, result);
        assertEquals(RoomStatus.UNAVAILABLE, room.getStatus());
        assertNotNull(room.getUpdatedAt());
        verify(roomRepository).countActiveContractsByRoomId(ROOM_ID);
        verify(roomRepository).saveAndFlush(room);
        verifyNoInteractions(postRepository);
    }

    @Test
    void updateRoomStatus_marksRoomAsRentedWhenThereIsNoActiveContract() {
        Room room = room(hostel(owner()));
        UpdateRoomStatusRequest request = new UpdateRoomStatusRequest(RoomStatus.RENTED);
        RoomResponse expected = roomResponse();

        when(roomRepository.findById(ROOM_ID)).thenReturn(Optional.of(room));
        when(roomRepository.countActiveContractsByRoomId(ROOM_ID)).thenReturn(0L);
        when(roomRepository.saveAndFlush(room)).thenReturn(room);
        when(roomMapper.toResponse(room)).thenReturn(expected);

        RoomResponse result = roomService.updateRoomStatus(OWNER_ID, ROOM_ID, request);

        assertSame(expected, result);
        assertEquals(RoomStatus.RENTED, room.getStatus());
        assertNotNull(room.getUpdatedAt());
        verify(roomRepository).saveAndFlush(room);
    }

    @Test
    void updateRoomStatus_toRented_marksPublishedPostAsRented() {
        Room room = room(hostel(owner()));
        Post post = new Post();
        post.setId(15L);
        post.setRoom(room);
        post.setStatus(PostStatus.PUBLISHED);
        UpdateRoomStatusRequest request = new UpdateRoomStatusRequest(RoomStatus.RENTED);

        when(roomRepository.findById(ROOM_ID)).thenReturn(Optional.of(room));
        when(roomRepository.countActiveContractsByRoomId(ROOM_ID)).thenReturn(0L);
        when(roomRepository.saveAndFlush(room)).thenReturn(room);
        when(postRepository.findFirstByRoom_IdAndStatusInOrderByCreatedAtDescIdDesc(
                ROOM_ID, List.of(PostStatus.PUBLISHED))).thenReturn(Optional.of(post));
        when(postRepository.saveAndFlush(post)).thenReturn(post);
        when(roomMapper.toResponse(room)).thenReturn(roomResponse());

        roomService.updateRoomStatus(OWNER_ID, ROOM_ID, request);

        assertEquals(PostStatus.RENTED, post.getStatus());
        assertNotNull(post.getUpdatedAt());
        verify(postRepository).saveAndFlush(post);
    }

    @Test
    void updateRoomStatus_toAvailable_republishesRentedPost() {
        Room room = room(hostel(owner()));
        room.setStatus(RoomStatus.RENTED);
        Post post = new Post();
        post.setId(15L);
        post.setRoom(room);
        post.setStatus(PostStatus.RENTED);
        UpdateRoomStatusRequest request = new UpdateRoomStatusRequest(RoomStatus.AVAILABLE);

        when(roomRepository.findById(ROOM_ID)).thenReturn(Optional.of(room));
        when(roomRepository.countActiveContractsByRoomId(ROOM_ID)).thenReturn(0L);
        when(roomRepository.saveAndFlush(room)).thenReturn(room);
        when(postRepository.findFirstByRoom_IdAndStatusInOrderByCreatedAtDescIdDesc(
                ROOM_ID, List.of(PostStatus.RENTED))).thenReturn(Optional.of(post));
        when(postRepository.saveAndFlush(post)).thenReturn(post);
        when(roomMapper.toResponse(room)).thenReturn(roomResponse());

        roomService.updateRoomStatus(OWNER_ID, ROOM_ID, request);

        assertEquals(PostStatus.PUBLISHED, post.getStatus());
        assertNotNull(post.getUpdatedAt());
        verify(postRepository).saveAndFlush(post);
    }

    @Test
    void updateRoomStatus_toRented_leavesRoomWithoutPublishedPostUntouched() {
        Room room = room(hostel(owner()));
        UpdateRoomStatusRequest request = new UpdateRoomStatusRequest(RoomStatus.RENTED);

        when(roomRepository.findById(ROOM_ID)).thenReturn(Optional.of(room));
        when(roomRepository.countActiveContractsByRoomId(ROOM_ID)).thenReturn(0L);
        when(roomRepository.saveAndFlush(room)).thenReturn(room);
        when(postRepository.findFirstByRoom_IdAndStatusInOrderByCreatedAtDescIdDesc(
                ROOM_ID, List.of(PostStatus.PUBLISHED))).thenReturn(Optional.empty());
        when(roomMapper.toResponse(room)).thenReturn(roomResponse());

        roomService.updateRoomStatus(OWNER_ID, ROOM_ID, request);

        verify(postRepository, never()).saveAndFlush(any(Post.class));
    }

    @Test
    void updateRoomStatus_sameStatusDoesNotSave() {
        Room room = room(hostel(owner()));
        room.setStatus(RoomStatus.UNAVAILABLE);
        UpdateRoomStatusRequest request = new UpdateRoomStatusRequest(RoomStatus.UNAVAILABLE);
        RoomResponse expected = roomResponse();

        when(roomRepository.findById(ROOM_ID)).thenReturn(Optional.of(room));
        when(roomMapper.toResponse(room)).thenReturn(expected);

        RoomResponse result = roomService.updateRoomStatus(OWNER_ID, ROOM_ID, request);

        assertSame(expected, result);
        assertEquals(RoomStatus.UNAVAILABLE, room.getStatus());
        verify(roomRepository, never()).countActiveContractsByRoomId(any());
        verify(roomRepository, never()).saveAndFlush(any(Room.class));
    }

    @Test
    void updateRoomStatus_rejectsRoomWithActiveContract() {
        Room room = room(hostel(owner()));
        UpdateRoomStatusRequest request = new UpdateRoomStatusRequest(RoomStatus.UNAVAILABLE);

        when(roomRepository.findById(ROOM_ID)).thenReturn(Optional.of(room));
        when(roomRepository.countActiveContractsByRoomId(ROOM_ID)).thenReturn(1L);

        AppException exception = assertThrows(AppException.class,
                () -> roomService.updateRoomStatus(OWNER_ID, ROOM_ID, request));

        assertEquals(ErrorCode.ROOM_STATUS_UPDATE_CONFLICT, exception.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, exception.getHttpStatus());
        assertEquals(RoomStatus.AVAILABLE, room.getStatus());
        verify(roomRepository, never()).saveAndFlush(any(Room.class));
        verifyNoInteractions(roomMapper);
    }

    @Test
    void updateRoomStatus_rejectsOtherOwner() {
        User otherOwner = owner();
        otherOwner.setId(OWNER_ID + 1);
        Room room = room(hostel(otherOwner));
        UpdateRoomStatusRequest request = new UpdateRoomStatusRequest(RoomStatus.UNAVAILABLE);

        when(roomRepository.findById(ROOM_ID)).thenReturn(Optional.of(room));

        AppException exception = assertThrows(AppException.class,
                () -> roomService.updateRoomStatus(OWNER_ID, ROOM_ID, request));

        assertEquals(ErrorCode.AUTH_FORBIDDEN, exception.getErrorCode());
        assertEquals(HttpStatus.FORBIDDEN, exception.getHttpStatus());
        verify(roomRepository, never()).countActiveContractsByRoomId(any());
        verify(roomRepository, never()).saveAndFlush(any(Room.class));
        verifyNoInteractions(roomMapper);
    }

    @Test
    void updateRoomStatus_rejectsUnknownRoom() {
        UpdateRoomStatusRequest request = new UpdateRoomStatusRequest(RoomStatus.UNAVAILABLE);

        when(roomRepository.findById(ROOM_ID)).thenReturn(Optional.empty());

        AppException exception = assertThrows(AppException.class,
                () -> roomService.updateRoomStatus(OWNER_ID, ROOM_ID, request));

        assertEquals(ErrorCode.ROOM_NOT_FOUND, exception.getErrorCode());
        assertEquals(HttpStatus.NOT_FOUND, exception.getHttpStatus());
        verify(roomRepository, never()).countActiveContractsByRoomId(any());
        verify(roomRepository, never()).saveAndFlush(any(Room.class));
        verifyNoInteractions(roomMapper);
    }

    @Test
    void updateRoomStatus_rejectsInvalidStatusViaValidatorGuard() {
        Room room = room(hostel(owner()));
        UpdateRoomStatusRequest request = new UpdateRoomStatusRequest("MAINTENANCE");

        when(roomRepository.findById(ROOM_ID)).thenReturn(Optional.of(room));

        AppException exception = assertThrows(AppException.class,
                () -> roomService.updateRoomStatus(OWNER_ID, ROOM_ID, request));

        assertEquals(ErrorCode.VALIDATION_FAILED, exception.getErrorCode());
        assertEquals(HttpStatus.BAD_REQUEST, exception.getHttpStatus());
        assertEquals(RoomStatus.AVAILABLE, room.getStatus());
        verify(roomRepository, never()).countActiveContractsByRoomId(any());
        verify(roomRepository, never()).saveAndFlush(any(Room.class));
        verifyNoInteractions(roomMapper);
    }

    @Test
    void getRoomTenant_returnsTenantFromActiveContract() {
        Room room = room(hostel(owner()));
        room.setStatus(RoomStatus.RENTED);
        RentalContract contract = contract(room, renter(), RentalContractStatus.ACTIVE,
                LocalDateTime.of(2026, 10, 31, 13, 57));

        when(roomRepository.findById(ROOM_ID)).thenReturn(Optional.of(room));
        when(rentalContractRepository.findByRoom_IdAndStatusInOrderByCreatedAtDescIdDesc(
                ROOM_ID, currentTenantStatuses())).thenReturn(List.of(contract));

        RoomTenantResponse result = roomService.getRoomTenant(OWNER_ID, ROOM_ID);

        assertNotNull(result);
        assertEquals(2L, result.contractId());
        assertEquals(1L, result.rentalRequestId());
        assertEquals(21L, result.renterId());
        assertEquals("Nguyễn Văn Dev", result.fullName());
        assertEquals("0932569878", result.phone());
        assertEquals("anhdevviet@gmail.com", result.email());
        assertEquals("https://example.com/avatar.jpg", result.avatarUrl());
        assertEquals(RentalContractStatus.ACTIVE, result.contractStatus());
        assertEquals(contract.getStartDate(), result.startDate());
        assertEquals(contract.getEndDate(), result.endDate());
        assertEquals(new BigDecimal("3500000"), result.monthlyPrice());
        assertEquals(new BigDecimal("7000000"), result.deposit());
        assertEquals(5, result.paymentDueDay());
    }

    @Test
    void getRoomTenant_prefersActiveContractOverNewerReservation() {
        Room room = room(hostel(owner()));
        RentalContract active = contract(room, renter(), RentalContractStatus.ACTIVE,
                LocalDateTime.of(2026, 10, 1, 9, 0));
        RentalContract draft = contract(room, renter(), RentalContractStatus.DRAFT,
                LocalDateTime.of(2026, 10, 31, 9, 0));
        draft.setId(3L);

        when(roomRepository.findById(ROOM_ID)).thenReturn(Optional.of(room));
        when(rentalContractRepository.findByRoom_IdAndStatusInOrderByCreatedAtDescIdDesc(
                ROOM_ID, currentTenantStatuses())).thenReturn(List.of(draft, active));

        RoomTenantResponse result = roomService.getRoomTenant(OWNER_ID, ROOM_ID);

        assertNotNull(result);
        assertEquals(2L, result.contractId());
        assertEquals(RentalContractStatus.ACTIVE, result.contractStatus());
    }

    @Test
    void getRoomTenant_returnsNullWhenRoomHasNoCurrentContract() {
        Room room = room(hostel(owner()));

        when(roomRepository.findById(ROOM_ID)).thenReturn(Optional.of(room));
        when(rentalContractRepository.findByRoom_IdAndStatusInOrderByCreatedAtDescIdDesc(
                ROOM_ID, currentTenantStatuses())).thenReturn(List.of());

        assertNull(roomService.getRoomTenant(OWNER_ID, ROOM_ID));
    }

    @Test
    void getRoomTenant_rejectsAnotherOwner() {
        Room room = room(hostel(owner()));

        when(roomRepository.findById(ROOM_ID)).thenReturn(Optional.of(room));

        AppException exception = assertThrows(AppException.class,
                () -> roomService.getRoomTenant(999L, ROOM_ID));

        assertEquals(ErrorCode.AUTH_FORBIDDEN, exception.getErrorCode());
        assertEquals(HttpStatus.FORBIDDEN, exception.getHttpStatus());
        verifyNoInteractions(rentalContractRepository);
    }

    private List<String> currentTenantStatuses() {
        return List.of(RentalContractStatus.ACTIVE, RentalContractStatus.PENDING_SIGNATURE,
                RentalContractStatus.DRAFT);
    }

    private RentalContract contract(Room room, User renter, String status,
            LocalDateTime createdAt) {
        RentalRequest request = new RentalRequest();
        request.setId(1L);
        request.setRoom(room);
        request.setRenter(renter);

        RentalContract contract = new RentalContract();
        contract.setId(2L);
        contract.setRentalRequest(request);
        contract.setRoom(room);
        contract.setOwner(room.getHostel().getOwner());
        contract.setRenter(renter);
        contract.setStatus(status);
        contract.setStartDate(LocalDateTime.of(2026, 11, 1, 0, 0));
        contract.setEndDate(LocalDateTime.of(2027, 11, 1, 0, 0));
        contract.setMonthlyPrice(new BigDecimal("3500000"));
        contract.setDeposit(new BigDecimal("7000000"));
        contract.setPaymentDueDay(5);
        contract.setCreatedAt(createdAt);
        return contract;
    }

    private User renter() {
        User renter = new User();
        renter.setId(21L);
        renter.setFullName("Nguyễn Văn Dev");
        renter.setPhone("0932569878");
        renter.setEmail("anhdevviet@gmail.com");
        renter.setAvatarUrl("https://example.com/avatar.jpg");
        return renter;
    }

    private Room room(Hostel hostel) {
        Room room = new Room();
        room.setId(ROOM_ID);
        room.setHostel(hostel);
        room.setName("Phòng 101");
        room.setDescription("Phòng thoáng mát");
        room.setPrice(new BigDecimal("2000000"));
        room.setDeposit(new BigDecimal("1000000"));
        room.setArea(new BigDecimal("18.5"));
        room.setStatus(RoomStatus.AVAILABLE);
        room.setCreatedAt(LocalDateTime.now());
        return room;
    }

    private RoomResponse roomResponse() {
        return new RoomResponse(
                ROOM_ID,
                HOSTEL_ID,
                "Nhà trọ An",
                "Phòng 101",
                "Phòng thoáng mát",
                new BigDecimal("2000000"),
                new BigDecimal("1000000"),
                new BigDecimal("18.5"),
                RoomStatus.AVAILABLE,
                LocalDateTime.now(),
                null);
    }

    private User owner() {
        User owner = new User();
        owner.setId(OWNER_ID);
        owner.setFullName("Nguyễn Văn Chủ");
        owner.setEmail("owner@example.com");
        return owner;
    }

    private Hostel hostel(User owner) {
        Hostel hostel = new Hostel();
        hostel.setId(HOSTEL_ID);
        hostel.setOwner(owner);
        hostel.setName("Nhà trọ An");
        hostel.setAddress("1 Lê Lợi");
        hostel.setProvince("TP. Hồ Chí Minh");
        hostel.setStatus(HostelStatus.ACTIVE);
        return hostel;
    }

    @Test
    void deleteRoom_deletesRemoteRoomImagesAfterDatabaseDelete() {
        Room room = room(hostel(owner()));
        RoomImage image = new RoomImage();
        image.setDeleteUrl("https://ibb.co/delete/room-image");

        when(roomRepository.findById(ROOM_ID)).thenReturn(Optional.of(room));
        when(roomImageRepository.findByRoom_IdOrderBySortOrderAscIdAsc(ROOM_ID))
                .thenReturn(List.of(image));

        roomService.deleteRoom(OWNER_ID, ROOM_ID);

        verify(roomRepository).delete(room);
        verify(roomRepository).flush();
        verify(roomImageStorageService).delete("https://ibb.co/delete/room-image");
    }

    @Test
    void deleteRoom_keepsRemoteRoomImagesWhenDatabaseDeleteFails() {
        Room room = room(hostel(owner()));
        RoomImage image = new RoomImage();
        image.setDeleteUrl("https://ibb.co/delete/room-image");

        when(roomRepository.findById(ROOM_ID)).thenReturn(Optional.of(room));
        when(roomImageRepository.findByRoom_IdOrderBySortOrderAscIdAsc(ROOM_ID))
                .thenReturn(List.of(image));
        doThrow(new DataIntegrityViolationException("fk")).when(roomRepository).flush();

        AppException exception = assertThrows(AppException.class,
                () -> roomService.deleteRoom(OWNER_ID, ROOM_ID));

        assertEquals(ErrorCode.ROOM_DELETE_CONFLICT, exception.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, exception.getHttpStatus());
        verifyNoInteractions(roomImageStorageService);
    }

    @Test
    void searchRooms_returnsMappedPageWithRequestedPagingAndSorts() {
        Room room = room(hostel(owner()));
        RoomSearchResponse expected = roomSearchResponse();
        SearchRequest request = new SearchRequest(
                List.of(new FilterCriteria("hostel.province", "Hồ Chí Minh", FilterOperation.LIKE)),
                List.of(new SortCriteria("price", "ASC"), new SortCriteria("id", "DESC")));

        when(roomRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(room), PageRequest.of(1, 9), 10));
        when(roomMapper.toSearchResponse(room)).thenReturn(expected);

        PageResponse<RoomSearchResponse> result = roomService.searchRooms(request, PageRequest.of(1, 9));

        assertEquals(List.of(expected), result.content());
        assertEquals(1, result.page());
        assertEquals(9, result.size());
        assertEquals(10, result.totalElements());
        assertEquals(2, result.totalPages());

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(roomRepository).findAll(any(Specification.class), captor.capture());
        assertEquals(1, captor.getValue().getPageNumber());
        assertEquals(9, captor.getValue().getPageSize());
        assertEquals(Sort.by(Sort.Order.asc("price"), Sort.Order.desc("id")),
                captor.getValue().getSort());
    }

    @Test
    void searchRooms_usesDefaultSortWhenNoSortsProvided() {
        Room room = room(hostel(owner()));

        when(roomRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(room), PageRequest.of(0, 9), 1));
        when(roomMapper.toSearchResponse(room)).thenReturn(roomSearchResponse());

        roomService.searchRooms(new SearchRequest(null, null), PageRequest.of(0, 9));

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(roomRepository).findAll(any(Specification.class), captor.capture());
        assertEquals(Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")),
                captor.getValue().getSort());
    }

    @Test
    void searchRooms_clampsPageSizeToMaximum() {
        Room room = room(hostel(owner()));

        when(roomRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(room)));
        when(roomMapper.toSearchResponse(room)).thenReturn(roomSearchResponse());

        roomService.searchRooms(new SearchRequest(null, null), PageRequest.of(0, 100));

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(roomRepository).findAll(any(Specification.class), captor.capture());
        assertEquals(50, captor.getValue().getPageSize());
    }

    @Test
    void searchRooms_usesPublicDefaultPageSizeWhenPageableSizeIsMissing() {
        Room room = room(hostel(owner()));
        Pageable pageable = mock(Pageable.class);

        when(pageable.getPageNumber()).thenReturn(0);
        when(pageable.getPageSize()).thenReturn(0);
        when(roomRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(room)));
        when(roomMapper.toSearchResponse(room)).thenReturn(roomSearchResponse());

        roomService.searchRooms(new SearchRequest(null, null), pageable);

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(roomRepository).findAll(any(Specification.class), captor.capture());
        assertEquals(9, captor.getValue().getPageSize());
    }

    @Test
    void searchRooms_appliesPublicScopeAndAllFilters() {
        Room room = room(hostel(owner()));

        when(roomRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(room)));
        when(roomMapper.toSearchResponse(room)).thenReturn(roomSearchResponse());

        SearchRequest request = new SearchRequest(List.of(
                new FilterCriteria("keyword", " 100% ", FilterOperation.LIKE),
                new FilterCriteria("status", "RENTED", FilterOperation.EQ),
                new FilterCriteria("hostel.province", "Hồ Chí Minh", FilterOperation.LIKE),
                new FilterCriteria("price", 1000000, FilterOperation.GTE),
                new FilterCriteria("price", 3000000, FilterOperation.LTE),
                new FilterCriteria("area", 15, FilterOperation.GTE),
                new FilterCriteria("area", 25, FilterOperation.LTE)), null);

        roomService.searchRooms(request, PageRequest.of(0, 9));

        ArgumentCaptor<Specification<Room>> captor = ArgumentCaptor.forClass(Specification.class);
        verify(roomRepository).findAll(captor.capture(), any(Pageable.class));

        Root<Room> root = mock(Root.class, RETURNS_DEEP_STUBS);
        CriteriaQuery<?> query = mock(CriteriaQuery.class, RETURNS_DEEP_STUBS);
        CriteriaBuilder builder = mock(CriteriaBuilder.class, RETURNS_DEEP_STUBS);
        Subquery<Long> publishedPost = mock(Subquery.class, RETURNS_DEEP_STUBS);
        when(query.subquery(Long.class)).thenReturn(publishedPost);

        captor.getValue().toPredicate(root, query, builder);

        verify(builder).equal(any(Expression.class), eq(RoomStatus.AVAILABLE));
        verify(builder).equal(any(Expression.class), eq(HostelStatus.ACTIVE));
        verify(builder).equal(any(Expression.class), eq(PostStatus.PUBLISHED));
        verify(builder).equal(any(Expression.class), eq("RENTED"));
        verify(builder).exists(publishedPost);
        verify(builder, times(6)).like(any(), eq("%100!%%"), eq('!'));
        verify(builder).like(any(Expression.class), eq("%hồ chí minh%"));
        verify(builder).greaterThanOrEqualTo(any(), eq(1000000));
        verify(builder).lessThanOrEqualTo(any(), eq(3000000));
        verify(builder).greaterThanOrEqualTo(any(), eq(15));
        verify(builder).lessThanOrEqualTo(any(), eq(25));
    }

    @Test
    void searchHostelRooms_returnsMappedPageForOwnedHostel() {
        Hostel hostel = hostel(owner());
        Room room = room(hostel);
        RoomResponse expected = roomResponse();
        SearchRequest request = new SearchRequest(
                List.of(new FilterCriteria("status", RoomStatus.AVAILABLE, FilterOperation.EQ)),
                List.of(new SortCriteria("price", "ASC"), new SortCriteria("id", "DESC")));

        when(hostelRepository.findById(HOSTEL_ID)).thenReturn(Optional.of(hostel));
        when(roomRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(room), PageRequest.of(0, 12), 1));
        when(roomMapper.toResponse(room)).thenReturn(expected);

        PageResponse<RoomResponse> result = roomService.searchHostelRooms(
                OWNER_ID, HOSTEL_ID, request, PageRequest.of(0, 12));

        assertEquals(List.of(expected), result.content());
        assertEquals(1, result.totalElements());

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(roomRepository).findAll(any(Specification.class), captor.capture());
        assertEquals(Sort.by(Sort.Order.asc("price"), Sort.Order.desc("id")),
                captor.getValue().getSort());
    }

    @Test
    void searchHostelRooms_usesDefaultSortWhenNoSortsProvided() {
        Hostel hostel = hostel(owner());
        Room room = room(hostel);

        when(hostelRepository.findById(HOSTEL_ID)).thenReturn(Optional.of(hostel));
        when(roomRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(room)));
        when(roomMapper.toResponse(room)).thenReturn(roomResponse());

        roomService.searchHostelRooms(
                OWNER_ID, HOSTEL_ID, new SearchRequest(null, null), PageRequest.of(0, 12));

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(roomRepository).findAll(any(Specification.class), captor.capture());
        assertEquals(Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")),
                captor.getValue().getSort());
    }

    @Test
    void searchHostelRooms_usesHostelDefaultPageSizeWhenPageableSizeIsMissing() {
        Hostel hostel = hostel(owner());
        Room room = room(hostel);
        Pageable pageable = mock(Pageable.class);

        when(pageable.getPageNumber()).thenReturn(0);
        when(pageable.getPageSize()).thenReturn(0);
        when(hostelRepository.findById(HOSTEL_ID)).thenReturn(Optional.of(hostel));
        when(roomRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(room)));
        when(roomMapper.toResponse(room)).thenReturn(roomResponse());

        roomService.searchHostelRooms(OWNER_ID, HOSTEL_ID, new SearchRequest(null, null), pageable);

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(roomRepository).findAll(any(Specification.class), captor.capture());
        assertEquals(12, captor.getValue().getPageSize());
    }

    @Test
    void searchHostelRooms_appliesHostelScopeAndOwnerFilters() {
        Hostel hostel = hostel(owner());
        Room room = room(hostel);

        when(hostelRepository.findById(HOSTEL_ID)).thenReturn(Optional.of(hostel));
        when(roomRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(room)));
        when(roomMapper.toResponse(room)).thenReturn(roomResponse());

        SearchRequest request = new SearchRequest(List.of(
                new FilterCriteria("keyword", "Phòng_101", FilterOperation.LIKE),
                new FilterCriteria("status", RoomStatus.RENTED, FilterOperation.EQ)), null);

        roomService.searchHostelRooms(OWNER_ID, HOSTEL_ID, request, PageRequest.of(0, 12));

        ArgumentCaptor<Specification<Room>> captor = ArgumentCaptor.forClass(Specification.class);
        verify(roomRepository).findAll(captor.capture(), any(Pageable.class));

        Root<Room> root = mock(Root.class, RETURNS_DEEP_STUBS);
        CriteriaQuery<?> query = mock(CriteriaQuery.class, RETURNS_DEEP_STUBS);
        CriteriaBuilder builder = mock(CriteriaBuilder.class, RETURNS_DEEP_STUBS);

        captor.getValue().toPredicate(root, query, builder);

        verify(builder).equal(any(Expression.class), eq(HOSTEL_ID));
        verify(builder).equal(any(Expression.class), eq(RoomStatus.RENTED));
        verify(builder, times(2)).like(any(), eq("%phòng!_101%"), eq('!'));
        verify(root, never()).join(anyString());
    }

    @Test
    void searchHostelRooms_rejectsOtherOwner() {
        User otherOwner = owner();
        otherOwner.setId(OWNER_ID + 1);

        when(hostelRepository.findById(HOSTEL_ID)).thenReturn(Optional.of(hostel(otherOwner)));

        AppException exception = assertThrows(AppException.class,
                () -> roomService.searchHostelRooms(OWNER_ID, HOSTEL_ID,
                        new SearchRequest(null, null), PageRequest.of(0, 12)));

        assertEquals(ErrorCode.AUTH_FORBIDDEN, exception.getErrorCode());
        assertEquals(HttpStatus.FORBIDDEN, exception.getHttpStatus());
        verifyNoInteractions(roomRepository, roomMapper);
    }

    @Test
    void getPublicRoom_returnsRoomWhenVisibleInPublicSearch() {
        Room room = room(hostel(owner()));

        when(roomRepository.findOne(any(Specification.class))).thenReturn(Optional.of(room));

        Room result = roomService.getPublicRoom(ROOM_ID);

        assertSame(room, result);

        ArgumentCaptor<Specification<Room>> captor = ArgumentCaptor.forClass(Specification.class);
        verify(roomRepository).findOne(captor.capture());

        Root<Room> root = mock(Root.class, RETURNS_DEEP_STUBS);
        CriteriaQuery<?> query = mock(CriteriaQuery.class, RETURNS_DEEP_STUBS);
        CriteriaBuilder builder = mock(CriteriaBuilder.class, RETURNS_DEEP_STUBS);
        Subquery<Long> publishedPost = mock(Subquery.class, RETURNS_DEEP_STUBS);
        when(query.subquery(Long.class)).thenReturn(publishedPost);

        captor.getValue().toPredicate(root, query, builder);

        verify(builder).equal(any(Expression.class), eq(ROOM_ID));
        verify(builder).equal(any(Expression.class), eq(RoomStatus.AVAILABLE));
        verify(builder).equal(any(Expression.class), eq(HostelStatus.ACTIVE));
        verify(builder).equal(any(Expression.class), eq(PostStatus.PUBLISHED));
        verify(builder).exists(publishedPost);
    }

    @Test
    void getPublicRoom_rejectsRoomOutsidePublicSearch() {
        when(roomRepository.findOne(any(Specification.class))).thenReturn(Optional.empty());

        AppException exception = assertThrows(AppException.class,
                () -> roomService.getPublicRoom(ROOM_ID));

        assertEquals(ErrorCode.ROOM_NOT_FOUND, exception.getErrorCode());
        assertEquals(HttpStatus.NOT_FOUND, exception.getHttpStatus());
        verifyNoInteractions(roomMapper);
    }

    private RoomSearchResponse roomSearchResponse() {
        return new RoomSearchResponse(
                ROOM_ID,
                HOSTEL_ID,
                "Nhà trọ An",
                "1 Lê Lợi",
                "Phường Bến Nghé",
                "TP. Hồ Chí Minh",
                "Phòng 101",
                "Phòng thoáng mát",
                new BigDecimal("2000000"),
                new BigDecimal("1000000"),
                new BigDecimal("18.5"),
                RoomStatus.AVAILABLE,
                LocalDateTime.now(),
                null);
    }

    @Test
    void releaseRoomAfterContractCancelled_marksRoomAvailableAndRepublishesPost() {
        Room room = room(hostel(owner()));
        room.setStatus(RoomStatus.RENTED);
        Post post = new Post();
        post.setId(15L);
        post.setRoom(room);
        post.setStatus(PostStatus.RENTED);

        when(roomRepository.countActiveContractsByRoomId(ROOM_ID)).thenReturn(0L);
        when(roomRepository.findById(ROOM_ID)).thenReturn(Optional.of(room));
        when(roomRepository.saveAndFlush(room)).thenReturn(room);
        when(postRepository.findFirstByRoom_IdAndStatusInOrderByCreatedAtDescIdDesc(
                ROOM_ID, List.of(PostStatus.RENTED))).thenReturn(Optional.of(post));
        when(postRepository.saveAndFlush(post)).thenReturn(post);

        roomService.releaseRoomAfterContractCancelled(ROOM_ID);

        assertEquals(RoomStatus.AVAILABLE, room.getStatus());
        assertNotNull(room.getUpdatedAt());
        assertEquals(PostStatus.PUBLISHED, post.getStatus());
        assertNotNull(post.getUpdatedAt());
        verify(roomRepository).saveAndFlush(room);
        verify(postRepository).saveAndFlush(post);
    }

    @Test
    void releaseRoomAfterContractCancelled_keepsRoomWhenAnotherContractIsActive() {
        when(roomRepository.countActiveContractsByRoomId(ROOM_ID)).thenReturn(1L);

        roomService.releaseRoomAfterContractCancelled(ROOM_ID);

        verify(roomRepository, never()).findById(ROOM_ID);
        verify(roomRepository, never()).saveAndFlush(any(Room.class));
        verifyNoInteractions(postRepository);
    }

    @Test
    void releaseRoomAfterContractCancelled_ignoresRoomThatIsNotRented() {
        Room room = room(hostel(owner()));

        when(roomRepository.countActiveContractsByRoomId(ROOM_ID)).thenReturn(0L);
        when(roomRepository.findById(ROOM_ID)).thenReturn(Optional.of(room));

        roomService.releaseRoomAfterContractCancelled(ROOM_ID);

        assertEquals(RoomStatus.AVAILABLE, room.getStatus());
        verify(roomRepository, never()).saveAndFlush(any(Room.class));
        verifyNoInteractions(postRepository);
    }
}
