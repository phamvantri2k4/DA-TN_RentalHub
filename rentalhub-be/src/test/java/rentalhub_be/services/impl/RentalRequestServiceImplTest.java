package rentalhub_be.services.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import rentalhub_be.common.constant.RentalRequestStatus;
import rentalhub_be.common.constant.RentalRequestType;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.dto.rentalrequests.CreateRentalRequest;
import rentalhub_be.dto.rentalrequests.RentalRequestResponse;
import rentalhub_be.entities.Hostel;
import rentalhub_be.entities.RentalRequest;
import rentalhub_be.entities.Room;
import rentalhub_be.entities.User;
import rentalhub_be.mapper.RentalRequestMapper;
import rentalhub_be.repository.RentalRequestRepository;
import rentalhub_be.repository.UserRepository;
import rentalhub_be.services.RoomService;

class RentalRequestServiceImplTest {

    private static final Long RENTER_ID = 3L;
    private static final Long OWNER_ID = 7L;
    private static final Long ROOM_ID = 9L;

    private RentalRequestRepository rentalRequestRepository;
    private UserRepository userRepository;
    private RoomService roomService;
    private RentalRequestMapper rentalRequestMapper;
    private RentalRequestServiceImpl rentalRequestService;
    private User renter;
    private Room room;

    @BeforeEach
    void setUp() {
        rentalRequestRepository = mock(RentalRequestRepository.class);
        userRepository = mock(UserRepository.class);
        roomService = mock(RoomService.class);
        rentalRequestMapper = mock(RentalRequestMapper.class);
        rentalRequestService = new RentalRequestServiceImpl(
                rentalRequestRepository, userRepository, roomService, rentalRequestMapper);

        renter = new User();
        renter.setId(RENTER_ID);

        Hostel hostel = new Hostel();
        hostel.setId(5L);
        hostel.setName("Nhà trọ An");

        room = new Room();
        room.setId(ROOM_ID);
        room.setName("Phòng 101");
        room.setHostel(hostel);
    }

    @Test
    void createRentalRequest_savesPendingRentRequestForPublicRoom() {
        CreateRentalRequest request = new CreateRentalRequest(ROOM_ID, null, "  Muốn thuê  ");
        RentalRequestResponse expected = response(RentalRequestType.RENT, "Muốn thuê");

        when(userRepository.findById(RENTER_ID)).thenReturn(Optional.of(renter));
        when(roomService.getPublicRoom(ROOM_ID)).thenReturn(room);
        when(rentalRequestRepository.saveAndFlush(any(RentalRequest.class)))
                .thenAnswer(invocation -> {
                    RentalRequest saved = invocation.getArgument(0);
                    saved.setId(11L);
                    saved.setSentAt(LocalDateTime.of(2026, 10, 31, 9, 0));
                    return saved;
                });
        when(rentalRequestMapper.toResponse(any(RentalRequest.class))).thenReturn(expected);

        RentalRequestResponse result = rentalRequestService.createRentalRequest(RENTER_ID, request);

        assertSame(expected, result);

        ArgumentCaptor<RentalRequest> requestCaptor = ArgumentCaptor.forClass(RentalRequest.class);
        verify(rentalRequestRepository).saveAndFlush(requestCaptor.capture());
        RentalRequest saved = requestCaptor.getValue();
        assertSame(renter, saved.getRenter());
        assertSame(room, saved.getRoom());
        assertEquals(RentalRequestType.RENT, saved.getRequestType());
        assertEquals(RentalRequestStatus.PENDING, saved.getStatus());
        assertEquals("Muốn thuê", saved.getNote());

        ArgumentCaptor<Collection<String>> statusCaptor = ArgumentCaptor.forClass(Collection.class);
        verify(rentalRequestRepository).existsByRenter_IdAndRoom_IdAndRequestTypeAndStatusIn(
                eq(RENTER_ID), eq(ROOM_ID), eq(RentalRequestType.RENT), statusCaptor.capture());
        assertEquals(new ArrayList<>(RentalRequestStatus.ACTIVE_STATUSES),
                new ArrayList<>(statusCaptor.getValue()));
    }

    @Test
    void createRentalRequest_savesViewingRequestWithoutNote() {
        CreateRentalRequest request = new CreateRentalRequest(ROOM_ID, " viewing ", null);
        RentalRequestResponse expected = response(RentalRequestType.VIEWING, null);

        when(userRepository.findById(RENTER_ID)).thenReturn(Optional.of(renter));
        when(roomService.getPublicRoom(ROOM_ID)).thenReturn(room);
        when(rentalRequestRepository.saveAndFlush(any(RentalRequest.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(rentalRequestMapper.toResponse(any(RentalRequest.class))).thenReturn(expected);

        RentalRequestResponse result = rentalRequestService.createRentalRequest(RENTER_ID, request);

        assertSame(expected, result);
        ArgumentCaptor<RentalRequest> requestCaptor = ArgumentCaptor.forClass(RentalRequest.class);
        verify(rentalRequestRepository).saveAndFlush(requestCaptor.capture());
        assertEquals(RentalRequestType.VIEWING, requestCaptor.getValue().getRequestType());
        assertNull(requestCaptor.getValue().getNote());
    }

    @Test
    void createRentalRequest_rejectsActiveDuplicate() {
        when(rentalRequestRepository.existsByRenter_IdAndRoom_IdAndRequestTypeAndStatusIn(
                eq(RENTER_ID), eq(ROOM_ID), anyString(), anyCollection())).thenReturn(true);

        AppException exception = assertThrows(AppException.class, () -> rentalRequestService
                .createRentalRequest(RENTER_ID, new CreateRentalRequest(ROOM_ID, "RENT", null)));

        assertEquals(ErrorCode.RENTAL_REQUEST_ALREADY_EXISTS, exception.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, exception.getHttpStatus());
        verifyNoInteractions(userRepository, roomService);
        verify(rentalRequestRepository, never()).saveAndFlush(any(RentalRequest.class));
    }

    @Test
    void createRentalRequest_rejectsMissingRenter() {
        when(userRepository.findById(RENTER_ID)).thenReturn(Optional.empty());

        AppException exception = assertThrows(AppException.class, () -> rentalRequestService
                .createRentalRequest(RENTER_ID, new CreateRentalRequest(ROOM_ID, "RENT", null)));

        assertEquals(ErrorCode.USER_NOT_FOUND, exception.getErrorCode());
        assertEquals(HttpStatus.NOT_FOUND, exception.getHttpStatus());
        verifyNoInteractions(roomService);
        verify(rentalRequestRepository, never()).saveAndFlush(any(RentalRequest.class));
    }

    @Test
    void createRentalRequest_rejectsRoomOutsidePublicSearch() {
        when(userRepository.findById(RENTER_ID)).thenReturn(Optional.of(renter));
        when(roomService.getPublicRoom(ROOM_ID))
                .thenThrow(new AppException(ErrorCode.ROOM_NOT_FOUND,
                        "Không tìm thấy phòng.", HttpStatus.NOT_FOUND));

        AppException exception = assertThrows(AppException.class, () -> rentalRequestService
                .createRentalRequest(RENTER_ID, new CreateRentalRequest(ROOM_ID, "RENT", null)));

        assertEquals(ErrorCode.ROOM_NOT_FOUND, exception.getErrorCode());
        assertEquals(HttpStatus.NOT_FOUND, exception.getHttpStatus());
        verify(rentalRequestRepository, never()).saveAndFlush(any(RentalRequest.class));
    }

    @Test
    void getRentalRequests_returnsRenterRequestsSortedBySentAt() {
        RentalRequest rentalRequest = new RentalRequest();
        RentalRequestResponse expected = response(RentalRequestType.RENT, "Muốn thuê");

        when(rentalRequestRepository.findByRenter_Id(eq(RENTER_ID), any(Pageable.class)))
                .thenReturn(requestPage(rentalRequest));
        when(rentalRequestMapper.toResponse(rentalRequest)).thenReturn(expected);

        PageResponse<RentalRequestResponse> result = rentalRequestService.getRentalRequests(
                RENTER_ID, "RENTER", null, PageRequest.of(0, 9));

        assertEquals(1, result.totalElements());
        assertEquals(1, result.content().size());
        assertSame(expected, result.content().get(0));

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(rentalRequestRepository).findByRenter_Id(eq(RENTER_ID), pageableCaptor.capture());
        Sort.Order sentAtOrder = pageableCaptor.getValue().getSort().getOrderFor("sentAt");
        assertNotNull(sentAtOrder);
        assertEquals(Sort.Direction.DESC, sentAtOrder.getDirection());
    }

    @Test
    void getRentalRequests_filtersRenterRequestsByStatus() {
        RentalRequest rentalRequest = new RentalRequest();

        when(rentalRequestRepository.findByRenter_IdAndStatus(
                eq(RENTER_ID), eq(RentalRequestStatus.ACCEPTED), any(Pageable.class)))
                .thenReturn(requestPage(rentalRequest));

        rentalRequestService.getRentalRequests(
                RENTER_ID, "RENTER", " accepted ", PageRequest.of(0, 9));

        verify(rentalRequestRepository).findByRenter_IdAndStatus(
                eq(RENTER_ID), eq(RentalRequestStatus.ACCEPTED), any(Pageable.class));
    }

    @Test
    void getRentalRequests_returnsRequestsForOwnerHostels() {
        RentalRequest rentalRequest = new RentalRequest();

        when(rentalRequestRepository.findByRoom_Hostel_Owner_Id(eq(OWNER_ID), any(Pageable.class)))
                .thenReturn(requestPage(rentalRequest));

        rentalRequestService.getRentalRequests(
                OWNER_ID, "OWNER", null, PageRequest.of(0, 9));

        verify(rentalRequestRepository).findByRoom_Hostel_Owner_Id(
                eq(OWNER_ID), any(Pageable.class));
        verify(rentalRequestRepository, never()).findByRenter_Id(any(), any());
    }

    @Test
    void getRentalRequests_filtersOwnerRequestsByStatus() {
        RentalRequest rentalRequest = new RentalRequest();

        when(rentalRequestRepository.findByRoom_Hostel_Owner_IdAndStatus(
                eq(OWNER_ID), eq(RentalRequestStatus.PENDING), any(Pageable.class)))
                .thenReturn(requestPage(rentalRequest));

        rentalRequestService.getRentalRequests(
                OWNER_ID, "OWNER", "PENDING", PageRequest.of(0, 9));

        verify(rentalRequestRepository).findByRoom_Hostel_Owner_IdAndStatus(
                eq(OWNER_ID), eq(RentalRequestStatus.PENDING), any(Pageable.class));
    }

    @Test
    void getRentalRequests_rejectsUnknownStatus() {
        AppException exception = assertThrows(AppException.class, () -> rentalRequestService
                .getRentalRequests(RENTER_ID, "RENTER", "UNKNOWN", PageRequest.of(0, 9)));

        assertEquals(ErrorCode.VALIDATION_FAILED, exception.getErrorCode());
        assertEquals(HttpStatus.BAD_REQUEST, exception.getHttpStatus());
        verifyNoInteractions(rentalRequestRepository, rentalRequestMapper);
    }

    private Page<RentalRequest> requestPage(RentalRequest rentalRequest) {
        return new PageImpl<>(List.of(rentalRequest), PageRequest.of(0, 9), 1);
    }

    private RentalRequestResponse response(String requestType, String note) {
        return new RentalRequestResponse(
                11L,
                ROOM_ID,
                "Phòng 101",
                "Nhà trọ An",
                RENTER_ID,
                "Nguyễn Văn An",
                requestType,
                RentalRequestStatus.PENDING,
                note,
                LocalDateTime.of(2026, 10, 31, 9, 0),
                null);
    }
}
