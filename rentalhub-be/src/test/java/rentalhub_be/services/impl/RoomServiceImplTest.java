package rentalhub_be.services.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import rentalhub_be.common.constant.HostelStatus;
import rentalhub_be.common.constant.RoomStatus;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.dto.rooms.CreateRoomRequest;
import rentalhub_be.dto.rooms.RoomResponse;
import rentalhub_be.entities.Hostel;
import rentalhub_be.entities.Room;
import rentalhub_be.entities.User;
import rentalhub_be.mapper.RoomMapper;
import rentalhub_be.repository.HostelRepository;
import rentalhub_be.repository.RoomRepository;

class RoomServiceImplTest {

    private static final Long OWNER_ID = 1L;
    private static final Long HOSTEL_ID = 5L;
    private static final Long ROOM_ID = 9L;

    private RoomRepository roomRepository;
    private HostelRepository hostelRepository;
    private RoomMapper roomMapper;
    private RoomServiceImpl roomService;

    @BeforeEach
    void setUp() {
        roomRepository = mock(RoomRepository.class);
        hostelRepository = mock(HostelRepository.class);
        roomMapper = mock(RoomMapper.class);
        roomService = new RoomServiceImpl(roomRepository, hostelRepository, roomMapper);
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
}
