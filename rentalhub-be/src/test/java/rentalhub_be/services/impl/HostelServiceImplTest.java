package rentalhub_be.services.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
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
import org.springframework.http.HttpStatus;
import rentalhub_be.common.constant.HostelStatus;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.dto.hostels.CreateHostelRequest;
import rentalhub_be.dto.hostels.HostelResponse;
import rentalhub_be.dto.hostels.HostelRoomCount;
import rentalhub_be.dto.hostels.UpdateHostelLocationRequest;
import rentalhub_be.dto.hostels.UpdateHostelRequest;
import rentalhub_be.dto.hostels.UpdateHostelStatusRequest;
import rentalhub_be.entities.Hostel;
import rentalhub_be.entities.User;
import rentalhub_be.mapper.HostelMapper;
import rentalhub_be.repository.HostelRepository;
import rentalhub_be.repository.RoomRepository;
import rentalhub_be.repository.UserRepository;

class HostelServiceImplTest {

    private static final Long OWNER_ID = 1L;
    private static final Long HOSTEL_ID = 5L;

    private HostelRepository hostelRepository;
    private UserRepository userRepository;
    private RoomRepository roomRepository;
    private HostelMapper hostelMapper;
    private HostelServiceImpl hostelService;

    @BeforeEach
    void setUp() {
        hostelRepository = mock(HostelRepository.class);
        userRepository = mock(UserRepository.class);
        roomRepository = mock(RoomRepository.class);
        hostelMapper = mock(HostelMapper.class);
        when(roomRepository.countByHostel_Id(HOSTEL_ID)).thenReturn(0L);
        when(roomRepository.countGroupedByHostelIds(any())).thenReturn(List.of());
        hostelService = new HostelServiceImpl(
                hostelRepository, userRepository, roomRepository, hostelMapper,
                mock(rentalhub_be.ai.index.AiSearchIndexPublisher.class));
    }

    @Test
    void createHostel_createsActiveHostelForOwner() {
        User owner = owner();
        CreateHostelRequest request = new CreateHostelRequest(
                "  Nhà trọ An  ",
                "  1 Lê Lợi  ",
                "   ",
                "  TP. Hồ Chí Minh  ",
                null,
                null,
                "   ");
        HostelResponse expected = new HostelResponse(
                HOSTEL_ID,
                OWNER_ID,
                "Nhà trọ An",
                "1 Lê Lợi",
                null,
                "TP. Hồ Chí Minh",
                null,
                null,
                null,
                HostelStatus.ACTIVE,
                LocalDateTime.now(),
                null,
                0L);

        when(userRepository.findById(OWNER_ID)).thenReturn(Optional.of(owner));
        when(hostelRepository.save(any(Hostel.class))).thenAnswer(invocation -> {
            Hostel saved = invocation.getArgument(0);
            saved.setId(HOSTEL_ID);
            return saved;
        });
        when(hostelMapper.toResponse(any(Hostel.class), anyLong())).thenReturn(expected);

        HostelResponse result = hostelService.createHostel(OWNER_ID, request);

        assertSame(expected, result);
        ArgumentCaptor<Hostel> captor = ArgumentCaptor.forClass(Hostel.class);
        verify(hostelRepository).save(captor.capture());
        Hostel saved = captor.getValue();
        assertSame(owner, saved.getOwner());
        assertEquals("Nhà trọ An", saved.getName());
        assertEquals("1 Lê Lợi", saved.getAddress());
        assertNull(saved.getWard());
        assertEquals("TP. Hồ Chí Minh", saved.getProvince());
        assertNull(saved.getDescription());
        assertNull(saved.getLatitude());
        assertNull(saved.getLongitude());
        assertEquals(HostelStatus.ACTIVE, saved.getStatus());
    }

    @Test
    void createHostel_savesCoordinates() {
        User owner = owner();
        CreateHostelRequest request = new CreateHostelRequest(
                "Nhà trọ An",
                "1 Lê Lợi",
                "Phường Bến Nghé",
                "TP. Hồ Chí Minh",
                new BigDecimal("10.7765300"),
                new BigDecimal("106.7009800"),
                null);
        HostelResponse expected = new HostelResponse(
                HOSTEL_ID,
                OWNER_ID,
                "Nhà trọ An",
                "1 Lê Lợi",
                "Phường Bến Nghé",
                "TP. Hồ Chí Minh",
                request.latitude(),
                request.longitude(),
                null,
                HostelStatus.ACTIVE,
                LocalDateTime.now(),
                null,
                0L);

        when(userRepository.findById(OWNER_ID)).thenReturn(Optional.of(owner));
        when(hostelRepository.save(any(Hostel.class))).thenAnswer(invocation -> {
            Hostel saved = invocation.getArgument(0);
            saved.setId(HOSTEL_ID);
            return saved;
        });
        when(hostelMapper.toResponse(any(Hostel.class), anyLong())).thenReturn(expected);

        HostelResponse result = hostelService.createHostel(OWNER_ID, request);

        assertSame(expected, result);
        ArgumentCaptor<Hostel> captor = ArgumentCaptor.forClass(Hostel.class);
        verify(hostelRepository).save(captor.capture());
        Hostel saved = captor.getValue();
        assertEquals(request.latitude(), saved.getLatitude());
        assertEquals(request.longitude(), saved.getLongitude());
    }

    @Test
    void updateLocation_updatesCoordinatesForOwner() {
        User owner = owner();
        Hostel hostel = hostel(owner);
        UpdateHostelLocationRequest request = new UpdateHostelLocationRequest(
                new BigDecimal("21.0288313"),
                new BigDecimal("105.8525357"),
                "2 Nguyễn Huệ",
                "Phường Bến Nghé",
                "TP. Hồ Chí Minh");
        HostelResponse expected = new HostelResponse(
                HOSTEL_ID,
                OWNER_ID,
                "Nhà trọ An",
                "2 Nguyễn Huệ",
                "Phường Bến Nghé",
                "TP. Hồ Chí Minh",
                request.latitude(),
                request.longitude(),
                null,
                HostelStatus.ACTIVE,
                LocalDateTime.now(),
                LocalDateTime.now(),
                0L);

        when(hostelRepository.findById(HOSTEL_ID)).thenReturn(Optional.of(hostel));
        when(hostelRepository.save(hostel)).thenReturn(hostel);
        when(hostelMapper.toResponse(hostel, 0L)).thenReturn(expected);

        HostelResponse result = hostelService.updateLocation(OWNER_ID, HOSTEL_ID, request);

        assertSame(expected, result);
        assertEquals(request.latitude(), hostel.getLatitude());
        assertEquals(request.longitude(), hostel.getLongitude());
        assertEquals("2 Nguyễn Huệ", hostel.getAddress());
        assertEquals("Phường Bến Nghé", hostel.getWard());
        assertEquals("TP. Hồ Chí Minh", hostel.getProvince());
        assertNotNull(hostel.getUpdatedAt());
    }

    @Test
    void updateLocation_rejectsOtherOwner() {
        User otherOwner = owner();
        otherOwner.setId(OWNER_ID + 1);
        Hostel hostel = hostel(otherOwner);
        UpdateHostelLocationRequest request = new UpdateHostelLocationRequest(
                new BigDecimal("21.0288313"), new BigDecimal("105.8525357"), null, null, null);

        when(hostelRepository.findById(HOSTEL_ID)).thenReturn(Optional.of(hostel));

        AppException exception = assertThrows(AppException.class,
                () -> hostelService.updateLocation(OWNER_ID, HOSTEL_ID, request));

        assertEquals(ErrorCode.AUTH_FORBIDDEN, exception.getErrorCode());
        assertEquals(HttpStatus.FORBIDDEN, exception.getHttpStatus());
        verify(hostelRepository, never()).save(any(Hostel.class));
        verifyNoInteractions(hostelMapper);
    }

    @Test
    void updateLocation_rejectsUnknownHostel() {
        UpdateHostelLocationRequest request = new UpdateHostelLocationRequest(
                new BigDecimal("21.0288313"), new BigDecimal("105.8525357"), null, null, null);

        when(hostelRepository.findById(HOSTEL_ID)).thenReturn(Optional.empty());

        AppException exception = assertThrows(AppException.class,
                () -> hostelService.updateLocation(OWNER_ID, HOSTEL_ID, request));

        assertEquals(ErrorCode.HOSTEL_NOT_FOUND, exception.getErrorCode());
        assertEquals(HttpStatus.NOT_FOUND, exception.getHttpStatus());
        verify(hostelRepository, never()).save(any(Hostel.class));
        verifyNoInteractions(hostelMapper);
    }

    @Test
    void createHostel_rejectsUnknownOwner() {
        CreateHostelRequest request = new CreateHostelRequest(
                "Nhà trọ An", "1 Lê Lợi", null, "TP. Hồ Chí Minh", null, null, null);
        when(userRepository.findById(OWNER_ID)).thenReturn(Optional.empty());

        AppException exception = assertThrows(AppException.class,
                () -> hostelService.createHostel(OWNER_ID, request));

        assertEquals(ErrorCode.USER_NOT_FOUND, exception.getErrorCode());
        assertEquals(HttpStatus.NOT_FOUND, exception.getHttpStatus());
        verifyNoInteractions(hostelRepository, hostelMapper);
    }

    @Test
    void getMyHostels_returnsOnlyOwnerHostels() {
        User owner = owner();
        Hostel hostel = hostel(owner);
        HostelResponse expected = responseFor(hostel, 3L);
        Pageable requested = PageRequest.of(0, 10);

        when(hostelRepository.findByOwner_Id(eq(OWNER_ID), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(hostel)));
        when(roomRepository.countGroupedByHostelIds(List.of(HOSTEL_ID)))
                .thenReturn(List.of(new HostelRoomCount(HOSTEL_ID, 3L)));
        when(hostelMapper.toResponse(hostel, 3L)).thenReturn(expected);

        PageResponse<HostelResponse> result = hostelService.getMyHostels(OWNER_ID, "   ", requested);

        assertEquals(1, result.content().size());
        assertSame(expected, result.content().get(0));
        assertEquals(3L, result.content().get(0).roomCount());
        assertEquals(1, result.totalElements());
        verify(hostelRepository).findByOwner_Id(eq(OWNER_ID), any(Pageable.class));
        verify(roomRepository).countGroupedByHostelIds(List.of(HOSTEL_ID));
        verify(hostelRepository, never()).searchByOwner(any(), any(), any());
    }

    @Test
    void getMyHostels_searchesByKeyword() {
        User owner = owner();
        Hostel hostel = hostel(owner);
        HostelResponse expected = responseFor(hostel, 0L);
        Pageable requested = PageRequest.of(0, 10);

        when(hostelRepository.searchByOwner(eq(OWNER_ID), eq("an"), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(hostel)));
        when(hostelMapper.toResponse(hostel, 0L)).thenReturn(expected);

        PageResponse<HostelResponse> result = hostelService.getMyHostels(OWNER_ID, "  an  ", requested);

        assertEquals(1, result.content().size());
        assertSame(expected, result.content().get(0));
        verify(hostelRepository).searchByOwner(eq(OWNER_ID), eq("an"), any(Pageable.class));
        verify(hostelRepository, never()).findByOwner_Id(any(), any());
    }

    @Test
    void getMyHostel_returnsHostelForOwner() {
        User owner = owner();
        Hostel hostel = hostel(owner);
        HostelResponse expected = responseFor(hostel);

        when(hostelRepository.findById(HOSTEL_ID)).thenReturn(Optional.of(hostel));
        when(hostelMapper.toResponse(hostel, 0L)).thenReturn(expected);

        HostelResponse result = hostelService.getMyHostel(OWNER_ID, HOSTEL_ID);

        assertSame(expected, result);
        verify(hostelMapper).toResponse(hostel, 0L);
    }

    @Test
    void getMyHostel_rejectsOtherOwner() {
        User otherOwner = owner();
        otherOwner.setId(OWNER_ID + 1);
        Hostel hostel = hostel(otherOwner);

        when(hostelRepository.findById(HOSTEL_ID)).thenReturn(Optional.of(hostel));

        AppException exception = assertThrows(AppException.class,
                () -> hostelService.getMyHostel(OWNER_ID, HOSTEL_ID));

        assertEquals(ErrorCode.AUTH_FORBIDDEN, exception.getErrorCode());
        assertEquals(HttpStatus.FORBIDDEN, exception.getHttpStatus());
        verifyNoInteractions(hostelMapper);
    }

    @Test
    void getMyHostel_rejectsUnknownHostel() {
        when(hostelRepository.findById(HOSTEL_ID)).thenReturn(Optional.empty());

        AppException exception = assertThrows(AppException.class,
                () -> hostelService.getMyHostel(OWNER_ID, HOSTEL_ID));

        assertEquals(ErrorCode.HOSTEL_NOT_FOUND, exception.getErrorCode());
        assertEquals(HttpStatus.NOT_FOUND, exception.getHttpStatus());
        verifyNoInteractions(hostelMapper);
    }

    @Test
    void updateHostel_updatesOwnerHostelDetails() {
        User owner = owner();
        Hostel hostel = hostel(owner);
        UpdateHostelRequest request = new UpdateHostelRequest(
                "Nhà trọ mới", "12 Lê Lợi", "Phường Bến Nghé", "TP. Hồ Chí Minh",
                new BigDecimal("10.7765300"), new BigDecimal("106.7009800"), "Mô tả mới");
        when(hostelRepository.findById(HOSTEL_ID)).thenReturn(Optional.of(hostel));
        when(hostelRepository.save(hostel)).thenReturn(hostel);
        when(hostelMapper.toResponse(hostel, 0L)).thenAnswer(invocation -> responseFor(hostel));

        HostelResponse result = hostelService.updateHostel(OWNER_ID, HOSTEL_ID, request);

        assertEquals("Nhà trọ mới", result.name());
        assertEquals("12 Lê Lợi", hostel.getAddress());
        assertEquals("Phường Bến Nghé", hostel.getWard());
        assertEquals("TP. Hồ Chí Minh", hostel.getProvince());
        assertEquals(request.latitude(), hostel.getLatitude());
        assertEquals(request.longitude(), hostel.getLongitude());
        assertEquals("Mô tả mới", hostel.getDescription());
        assertNotNull(hostel.getUpdatedAt());
        verify(hostelRepository).save(hostel);
    }

    @Test
    void updateHostel_rejectsOtherOwner() {
        User otherOwner = owner();
        otherOwner.setId(OWNER_ID + 1);
        when(hostelRepository.findById(HOSTEL_ID)).thenReturn(Optional.of(hostel(otherOwner)));
        UpdateHostelRequest request = new UpdateHostelRequest(
                "Nhà trọ mới", "12 Lê Lợi", null, "TP. Hồ Chí Minh", null, null, null);

        AppException exception = assertThrows(AppException.class,
                () -> hostelService.updateHostel(OWNER_ID, HOSTEL_ID, request));

        assertEquals(ErrorCode.AUTH_FORBIDDEN, exception.getErrorCode());
        assertEquals(HttpStatus.FORBIDDEN, exception.getHttpStatus());
        verify(hostelRepository, never()).save(any(Hostel.class));
        verifyNoInteractions(hostelMapper);
    }

    @Test
    void updateHostel_rejectsUnknownHostel() {
        when(hostelRepository.findById(HOSTEL_ID)).thenReturn(Optional.empty());
        UpdateHostelRequest request = new UpdateHostelRequest(
                "Nhà trọ mới", "12 Lê Lợi", null, "TP. Hồ Chí Minh", null, null, null);

        AppException exception = assertThrows(AppException.class,
                () -> hostelService.updateHostel(OWNER_ID, HOSTEL_ID, request));

        assertEquals(ErrorCode.HOSTEL_NOT_FOUND, exception.getErrorCode());
        assertEquals(HttpStatus.NOT_FOUND, exception.getHttpStatus());
        verify(hostelRepository, never()).save(any(Hostel.class));
        verifyNoInteractions(hostelMapper);
    }

    @Test
    void deleteHostel_deletesOwnedHostelWithoutRooms() {
        Hostel hostel = hostel(owner());
        when(hostelRepository.findById(HOSTEL_ID)).thenReturn(Optional.of(hostel));

        hostelService.deleteHostel(OWNER_ID, HOSTEL_ID);

        verify(hostelRepository).delete(hostel);
        verify(hostelRepository).flush();
    }

    @Test
    void deleteHostel_rejectsOtherOwner() {
        User otherOwner = owner();
        otherOwner.setId(OWNER_ID + 1);
        when(hostelRepository.findById(HOSTEL_ID)).thenReturn(Optional.of(hostel(otherOwner)));

        AppException exception = assertThrows(AppException.class,
                () -> hostelService.deleteHostel(OWNER_ID, HOSTEL_ID));

        assertEquals(ErrorCode.AUTH_FORBIDDEN, exception.getErrorCode());
        assertEquals(HttpStatus.FORBIDDEN, exception.getHttpStatus());
        verify(hostelRepository, never()).delete(any(Hostel.class));
    }

    @Test
    void deleteHostel_rejectsHostelWithRooms() {
        Hostel hostel = hostel(owner());
        when(hostelRepository.findById(HOSTEL_ID)).thenReturn(Optional.of(hostel));
        org.mockito.Mockito.doThrow(new org.springframework.dao.DataIntegrityViolationException("fk restrict"))
                .when(hostelRepository).flush();

        AppException exception = assertThrows(AppException.class,
                () -> hostelService.deleteHostel(OWNER_ID, HOSTEL_ID));

        assertEquals(ErrorCode.HOSTEL_DELETE_CONFLICT, exception.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, exception.getHttpStatus());
        verify(hostelRepository).delete(hostel);
    }

    @Test
    void deleteHostel_rejectsUnknownHostel() {
        when(hostelRepository.findById(HOSTEL_ID)).thenReturn(Optional.empty());

        AppException exception = assertThrows(AppException.class,
                () -> hostelService.deleteHostel(OWNER_ID, HOSTEL_ID));

        assertEquals(ErrorCode.HOSTEL_NOT_FOUND, exception.getErrorCode());
        assertEquals(HttpStatus.NOT_FOUND, exception.getHttpStatus());
        verify(hostelRepository, never()).delete(any(Hostel.class));
    }

    @Test
    void updateHostelStatus_deactivatesActiveHostel() {
        Hostel hostel = hostel(owner());
        when(hostelRepository.findById(HOSTEL_ID)).thenReturn(Optional.of(hostel));
        when(hostelRepository.save(hostel)).thenReturn(hostel);
        when(hostelMapper.toResponse(hostel, 0L)).thenAnswer(invocation -> responseFor(hostel));
        UpdateHostelStatusRequest request = new UpdateHostelStatusRequest(HostelStatus.INACTIVE);

        HostelResponse result = hostelService.updateHostelStatus(OWNER_ID, HOSTEL_ID, request);

        assertEquals(HostelStatus.INACTIVE, hostel.getStatus());
        assertEquals(HostelStatus.INACTIVE, result.status());
        assertNotNull(hostel.getUpdatedAt());
        verify(hostelRepository).save(hostel);
    }

    @Test
    void updateHostelStatus_activatesInactiveHostel() {
        Hostel inactive = hostel(owner());
        inactive.setStatus(HostelStatus.INACTIVE);
        when(hostelRepository.findById(HOSTEL_ID)).thenReturn(Optional.of(inactive));
        when(hostelRepository.save(inactive)).thenReturn(inactive);
        when(hostelMapper.toResponse(inactive, 0L)).thenAnswer(invocation -> responseFor(inactive));
        UpdateHostelStatusRequest request = new UpdateHostelStatusRequest(HostelStatus.ACTIVE);

        HostelResponse result = hostelService.updateHostelStatus(OWNER_ID, HOSTEL_ID, request);

        assertEquals(HostelStatus.ACTIVE, inactive.getStatus());
        assertEquals(HostelStatus.ACTIVE, result.status());
        assertNotNull(inactive.getUpdatedAt());
        verify(hostelRepository).save(inactive);
    }

    @Test
    void updateHostelStatus_sameStatusDoesNotSave() {
        Hostel hostel = hostel(owner());
        when(hostelRepository.findById(HOSTEL_ID)).thenReturn(Optional.of(hostel));
        when(hostelMapper.toResponse(hostel, 0L)).thenAnswer(invocation -> responseFor(hostel));
        UpdateHostelStatusRequest request = new UpdateHostelStatusRequest(HostelStatus.ACTIVE);

        HostelResponse result = hostelService.updateHostelStatus(OWNER_ID, HOSTEL_ID, request);

        assertEquals(HostelStatus.ACTIVE, result.status());
        verify(hostelRepository, never()).save(any(Hostel.class));
    }

    @Test
    void updateHostelStatus_rejectsOtherOwner() {
        User otherOwner = owner();
        otherOwner.setId(OWNER_ID + 1);
        when(hostelRepository.findById(HOSTEL_ID)).thenReturn(Optional.of(hostel(otherOwner)));
        UpdateHostelStatusRequest request = new UpdateHostelStatusRequest(HostelStatus.INACTIVE);

        AppException exception = assertThrows(AppException.class,
                () -> hostelService.updateHostelStatus(OWNER_ID, HOSTEL_ID, request));

        assertEquals(ErrorCode.AUTH_FORBIDDEN, exception.getErrorCode());
        assertEquals(HttpStatus.FORBIDDEN, exception.getHttpStatus());
        verify(hostelRepository, never()).save(any(Hostel.class));
        verifyNoInteractions(hostelMapper);
    }

    @Test
    void updateHostelStatus_rejectsUnknownHostel() {
        when(hostelRepository.findById(HOSTEL_ID)).thenReturn(Optional.empty());
        UpdateHostelStatusRequest request = new UpdateHostelStatusRequest(HostelStatus.INACTIVE);

        AppException exception = assertThrows(AppException.class,
                () -> hostelService.updateHostelStatus(OWNER_ID, HOSTEL_ID, request));

        assertEquals(ErrorCode.HOSTEL_NOT_FOUND, exception.getErrorCode());
        assertEquals(HttpStatus.NOT_FOUND, exception.getHttpStatus());
        verify(hostelRepository, never()).save(any(Hostel.class));
        verifyNoInteractions(hostelMapper);
    }

    @Test
    void updateHostelStatus_rejectsInvalidStatusViaValidatorGuard() {
        Hostel hostel = hostel(owner());
        when(hostelRepository.findById(HOSTEL_ID)).thenReturn(Optional.of(hostel));

        UpdateHostelStatusRequest request = new UpdateHostelStatusRequest(HostelStatus.SUSPENDED);

        AppException exception = assertThrows(AppException.class,
                () -> hostelService.updateHostelStatus(OWNER_ID, HOSTEL_ID, request));

        assertEquals(ErrorCode.VALIDATION_FAILED, exception.getErrorCode());
        assertEquals(HttpStatus.BAD_REQUEST, exception.getHttpStatus());
        verify(hostelRepository, never()).save(any(Hostel.class));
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

    private HostelResponse responseFor(Hostel hostel) {
        return responseFor(hostel, 0L);
    }

    private HostelResponse responseFor(Hostel hostel, long roomCount) {
        return new HostelResponse(
                hostel.getId(),
                hostel.getOwner().getId(),
                hostel.getName(),
                hostel.getAddress(),
                hostel.getWard(),
                hostel.getProvince(),
                hostel.getLatitude(),
                hostel.getLongitude(),
                hostel.getDescription(),
                hostel.getStatus(),
                hostel.getCreatedAt(),
                hostel.getUpdatedAt(),
                roomCount);
    }
}
