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
import static org.mockito.ArgumentMatchers.isNull;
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
import rentalhub_be.common.constant.RentalContractStatus;
import rentalhub_be.common.constant.RentalRequestStatus;
import rentalhub_be.common.constant.RentalRequestType;
import rentalhub_be.common.constant.RoomStatus;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.dto.rentalrequests.CreateRentalRequest;
import rentalhub_be.dto.rentalrequests.RentalRequestPendingSummary;
import rentalhub_be.dto.rentalrequests.RentalRequestResponse;
import rentalhub_be.dto.rentalrequests.RentalRequestTypeSummary;
import rentalhub_be.dto.rentalrequests.UpdateRentalRequestStatusRequest;
import rentalhub_be.dto.rooms.UpdateRoomStatusRequest;
import rentalhub_be.entities.Hostel;
import rentalhub_be.entities.RentalContract;
import rentalhub_be.entities.RentalRequest;
import rentalhub_be.entities.Room;
import rentalhub_be.entities.RoomTenantAssignment;
import rentalhub_be.entities.User;
import rentalhub_be.mapper.RentalRequestMapper;
import rentalhub_be.repository.RentalContractRepository;
import rentalhub_be.repository.RentalRequestRepository;
import rentalhub_be.repository.RoomTenantAssignmentRepository;
import rentalhub_be.repository.UserRepository;
import rentalhub_be.services.NotificationService;
import rentalhub_be.services.RoomService;

class RentalRequestServiceImplTest {

    private static final Long RENTER_ID = 3L;
    private static final Long OWNER_ID = 7L;
    private static final Long ROOM_ID = 9L;
    private RentalRequestRepository rentalRequestRepository;
    private UserRepository userRepository;
    private RoomService roomService;
    private RentalRequestMapper rentalRequestMapper;
    private RentalContractRepository rentalContractRepository;
    private RoomTenantAssignmentRepository roomTenantAssignmentRepository;
    private NotificationService notificationService;
    private User owner;
    private RentalRequestServiceImpl rentalRequestService;
    private User renter;
    private Room room;

    @BeforeEach
    void setUp() {
        rentalRequestRepository = mock(RentalRequestRepository.class);
        userRepository = mock(UserRepository.class);
        roomService = mock(RoomService.class);
        rentalRequestMapper = mock(RentalRequestMapper.class);
        rentalContractRepository = mock(RentalContractRepository.class);
        roomTenantAssignmentRepository = mock(RoomTenantAssignmentRepository.class);
        notificationService = mock(NotificationService.class);
        rentalRequestService = new RentalRequestServiceImpl(
                rentalRequestRepository, userRepository, roomService, rentalRequestMapper,
                rentalContractRepository, roomTenantAssignmentRepository, notificationService);

        renter = new User();
        renter.setId(RENTER_ID);
        renter.setFullName("Nguyễn Văn An");

        owner = new User();
        owner.setId(OWNER_ID);
        owner.setFullName("Chủ trọ Bình");

        Hostel hostel = new Hostel();
        hostel.setId(5L);
        hostel.setName("Nhà trọ An");
        hostel.setOwner(owner);

        room = new Room();
        room.setId(ROOM_ID);
        room.setName("Phòng 101");
        room.setHostel(hostel);
        room.setStatus(RoomStatus.AVAILABLE);
        room.setPrice(new java.math.BigDecimal("3500000"));
        room.setDeposit(new java.math.BigDecimal("7000000"));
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
        assertEquals(new ArrayList<>(List.of(RentalRequestStatus.PENDING)),
                new ArrayList<>(statusCaptor.getValue()));
        verify(rentalContractRepository).existsByRenter_IdAndRoom_IdAndStatusIn(
                eq(RENTER_ID), eq(ROOM_ID), anyCollection());
        verify(notificationService).notify(
                OWNER_ID,
                "RENTAL_REQUEST_CREATED",
                "Nguyễn Văn An gửi yêu cầu thuê Phòng 101 (Nhà trọ An).",
                "RENTAL_REQUEST",
                11L);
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
    void createRentalRequest_allowsNewRentRequestWhenPreviousContractIsTerminal() {
        CreateRentalRequest request = new CreateRentalRequest(ROOM_ID, "RENT", "Thuê lại");
        RentalRequestResponse expected = response(RentalRequestType.RENT, "Thuê lại");

        when(userRepository.findById(RENTER_ID)).thenReturn(Optional.of(renter));
        when(roomService.getPublicRoom(ROOM_ID)).thenReturn(room);
        when(rentalRequestRepository.saveAndFlush(any(RentalRequest.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(rentalRequestMapper.toResponse(any(RentalRequest.class))).thenReturn(expected);

        RentalRequestResponse result = rentalRequestService.createRentalRequest(RENTER_ID, request);

        assertSame(expected, result);
        verify(rentalContractRepository).existsByRenter_IdAndRoom_IdAndStatusIn(
                eq(RENTER_ID), eq(ROOM_ID), anyCollection());
    }

    @Test
    void createRentalRequest_rejectsNewRentRequestWhileCurrentContractExists() {
        when(rentalContractRepository.existsByRenter_IdAndRoom_IdAndStatusIn(
                eq(RENTER_ID), eq(ROOM_ID), anyCollection())).thenReturn(true);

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

        when(rentalRequestRepository.search(
                isNull(), eq(RENTER_ID), isNull(), isNull(), isNull(), any(Pageable.class)))
                .thenReturn(requestPage(rentalRequest));
        when(rentalRequestMapper.toResponse(rentalRequest)).thenReturn(expected);

        PageResponse<RentalRequestResponse> result = rentalRequestService.getRentalRequests(
                RENTER_ID, "RENTER", null, null, null, PageRequest.of(0, 9));

        assertEquals(1, result.totalElements());
        assertEquals(1, result.content().size());
        assertSame(expected, result.content().get(0));

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(rentalRequestRepository).search(
                isNull(), eq(RENTER_ID), isNull(), isNull(), isNull(), pageableCaptor.capture());
        Sort.Order sentAtOrder = pageableCaptor.getValue().getSort().getOrderFor("sentAt");
        assertNotNull(sentAtOrder);
        assertEquals(Sort.Direction.DESC, sentAtOrder.getDirection());
    }

    @Test
    void getRentalRequests_scopesToOwnerWhenRoleIsOwner() {
        RentalRequest rentalRequest = new RentalRequest();

        when(rentalRequestRepository.search(
                eq(OWNER_ID), isNull(), isNull(), isNull(), isNull(), any(Pageable.class)))
                .thenReturn(requestPage(rentalRequest));

        rentalRequestService.getRentalRequests(
                OWNER_ID, "OWNER", null, null, null, PageRequest.of(0, 9));

        verify(rentalRequestRepository).search(
                eq(OWNER_ID), isNull(), isNull(), isNull(), isNull(), any(Pageable.class));
        verify(rentalRequestRepository, never()).search(
                isNull(), eq(OWNER_ID), any(), any(), any(), any());
    }

    @Test
    void getRentalRequests_filtersRenterRequestsByStatus() {
        RentalRequest rentalRequest = new RentalRequest();

        when(rentalRequestRepository.search(
                isNull(), eq(RENTER_ID), isNull(), eq(RentalRequestStatus.ACCEPTED), isNull(),
                any(Pageable.class)))
                .thenReturn(requestPage(rentalRequest));

        rentalRequestService.getRentalRequests(
                RENTER_ID, "RENTER", " accepted ", null, null, PageRequest.of(0, 9));

        verify(rentalRequestRepository).search(
                isNull(), eq(RENTER_ID), isNull(), eq(RentalRequestStatus.ACCEPTED), isNull(),
                any(Pageable.class));
    }

    @Test
    void getRentalRequests_filtersRenterRequestsByRoom() {
        RentalRequest rentalRequest = new RentalRequest();

        when(rentalRequestRepository.search(
                isNull(), eq(RENTER_ID), eq(ROOM_ID), isNull(), isNull(), any(Pageable.class)))
                .thenReturn(requestPage(rentalRequest));

        rentalRequestService.getRentalRequests(
                RENTER_ID, "RENTER", null, null, ROOM_ID, PageRequest.of(0, 9));

        verify(rentalRequestRepository).search(
                isNull(), eq(RENTER_ID), eq(ROOM_ID), isNull(), isNull(), any(Pageable.class));
    }

    @Test
    void getRentalRequests_filtersRequestsByRequestType() {
        RentalRequest rentalRequest = new RentalRequest();

        when(rentalRequestRepository.search(
                isNull(), eq(RENTER_ID), isNull(), isNull(), eq(RentalRequestType.MOVE_OUT),
                any(Pageable.class)))
                .thenReturn(requestPage(rentalRequest));

        rentalRequestService.getRentalRequests(
                RENTER_ID, "RENTER", null, " move_out ", null, PageRequest.of(0, 9));

        verify(rentalRequestRepository).search(
                isNull(), eq(RENTER_ID), isNull(), isNull(), eq(RentalRequestType.MOVE_OUT),
                any(Pageable.class));
    }

    @Test
    void getRentalRequests_filtersOwnerRequestsByRoomAndStatus() {
        RentalRequest rentalRequest = new RentalRequest();

        when(rentalRequestRepository.search(
                eq(OWNER_ID), isNull(), eq(ROOM_ID), eq(RentalRequestStatus.PENDING), isNull(),
                any(Pageable.class)))
                .thenReturn(requestPage(rentalRequest));

        rentalRequestService.getRentalRequests(
                OWNER_ID, "OWNER", "PENDING", null, ROOM_ID, PageRequest.of(0, 9));

        verify(rentalRequestRepository).search(
                eq(OWNER_ID), isNull(), eq(ROOM_ID), eq(RentalRequestStatus.PENDING), isNull(),
                any(Pageable.class));
    }

    @Test
    void getRentalRequests_rejectsUnknownStatus() {
        AppException exception = assertThrows(AppException.class, () -> rentalRequestService
                .getRentalRequests(RENTER_ID, "RENTER", "UNKNOWN", null, null, PageRequest.of(0, 9)));

        assertEquals(ErrorCode.VALIDATION_FAILED, exception.getErrorCode());
        assertEquals(HttpStatus.BAD_REQUEST, exception.getHttpStatus());
        verifyNoInteractions(rentalRequestRepository, rentalRequestMapper);
    }

    @Test
    void getRentalRequests_rejectsUnknownRequestType() {
        AppException exception = assertThrows(AppException.class, () -> rentalRequestService
                .getRentalRequests(RENTER_ID, "RENTER", null, "UNKNOWN", null, PageRequest.of(0, 9)));

        assertEquals(ErrorCode.VALIDATION_FAILED, exception.getErrorCode());
        assertEquals(HttpStatus.BAD_REQUEST, exception.getHttpStatus());
        verifyNoInteractions(rentalRequestRepository, rentalRequestMapper);
    }

    @Test
    void getTypeSummary_returnsCountsPerRequestTypeForRenter() {
        when(rentalRequestRepository.countSearch(
                isNull(), eq(RENTER_ID), isNull(), isNull(), isNull())).thenReturn(5L);
        when(rentalRequestRepository.countSearch(
                isNull(), eq(RENTER_ID), isNull(), isNull(), eq(RentalRequestType.RENT))).thenReturn(2L);
        when(rentalRequestRepository.countSearch(
                isNull(), eq(RENTER_ID), isNull(), isNull(), eq(RentalRequestType.VIEWING))).thenReturn(1L);
        when(rentalRequestRepository.countSearch(
                isNull(), eq(RENTER_ID), isNull(), isNull(), eq(RentalRequestType.MOVE_OUT))).thenReturn(2L);

        RentalRequestTypeSummary summary = rentalRequestService.getTypeSummary(
                RENTER_ID, "RENTER", null, null);

        assertEquals(5, summary.total());
        assertEquals(2, summary.rent());
        assertEquals(1, summary.viewing());
        assertEquals(2, summary.moveOut());
    }

    @Test
    void getTypeSummary_scopesToOwnerAndAppliesStatus() {
        when(rentalRequestRepository.countSearch(
                eq(OWNER_ID), isNull(), eq(ROOM_ID), eq(RentalRequestStatus.PENDING), isNull()))
                .thenReturn(3L);

        RentalRequestTypeSummary summary = rentalRequestService.getTypeSummary(
                OWNER_ID, "OWNER", "PENDING", ROOM_ID);

        assertEquals(3, summary.total());
        verify(rentalRequestRepository).countSearch(
                eq(OWNER_ID), isNull(), eq(ROOM_ID), eq(RentalRequestStatus.PENDING),
                eq(RentalRequestType.MOVE_OUT));
    }

    @Test
    void updateRentalRequestStatus_acceptsRentRequestAndMarksRoomRented() {
        RentalRequest rentalRequest = requestWith(RentalRequestType.RENT, RentalRequestStatus.PENDING);
        RentalRequest competingRequest = requestWith(RentalRequestType.RENT,
                RentalRequestStatus.PENDING);
        competingRequest.setId(12L);
        RentalRequestResponse expected = response(RentalRequestType.RENT, "Muốn thuê",
                RentalRequestStatus.ACCEPTED);

        when(rentalRequestRepository.findById(11L)).thenReturn(Optional.of(rentalRequest));
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), anyString())).thenReturn(room);
        when(rentalRequestRepository.findByRoom_IdAndStatusAndIdNot(
                ROOM_ID, RentalRequestStatus.PENDING, 11L))
                .thenReturn(List.of(competingRequest));
        when(rentalRequestRepository.saveAndFlush(rentalRequest)).thenReturn(rentalRequest);
        when(rentalRequestMapper.toResponse(rentalRequest)).thenReturn(expected);

        RentalRequestResponse result = rentalRequestService.updateRentalRequestStatus(
                OWNER_ID, 11L, new UpdateRentalRequestStatusRequest(" accepted "));

        assertSame(expected, result);
        assertEquals(RentalRequestStatus.ACCEPTED, rentalRequest.getStatus());
        assertNotNull(rentalRequest.getUpdatedAt());
        verify(roomService).updateRoomStatus(OWNER_ID, ROOM_ID,
                new UpdateRoomStatusRequest(RoomStatus.RENTED));
        assertEquals(RentalRequestStatus.REJECTED, competingRequest.getStatus());
        assertNotNull(competingRequest.getUpdatedAt());
        verify(rentalRequestRepository).saveAll(List.of(competingRequest));
        verify(rentalRequestRepository).saveAndFlush(rentalRequest);
    }

    @Test
    void updateRentalRequestStatus_acceptingRentRequestCreatesActiveContract() {
        RentalRequest rentalRequest = requestWith(RentalRequestType.RENT, RentalRequestStatus.PENDING);
        RentalRequestResponse expected = response(RentalRequestType.RENT, "Muốn thuê",
                RentalRequestStatus.ACCEPTED);

        when(rentalRequestRepository.findById(11L)).thenReturn(Optional.of(rentalRequest));
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), anyString())).thenReturn(room);
        when(rentalRequestRepository.findByRoom_IdAndStatusAndIdNot(
                ROOM_ID, RentalRequestStatus.PENDING, 11L)).thenReturn(List.of());
        when(rentalRequestRepository.saveAndFlush(rentalRequest)).thenReturn(rentalRequest);
        when(rentalRequestMapper.toResponse(rentalRequest)).thenReturn(expected);
        List<String> savedStatuses = new java.util.ArrayList<>();
        List<RentalContract> savedContracts = new java.util.ArrayList<>();
        when(rentalContractRepository.saveAndFlush(any(RentalContract.class)))
                .thenAnswer(invocation -> {
                    RentalContract contract = invocation.getArgument(0);
                    savedStatuses.add(contract.getStatus());
                    savedContracts.add(contract);
                    return contract;
                });

        rentalRequestService.updateRentalRequestStatus(
                OWNER_ID, 11L, new UpdateRentalRequestStatusRequest("ACCEPTED"));

        verify(rentalContractRepository, org.mockito.Mockito.times(2))
                .saveAndFlush(any(RentalContract.class));
        // Lưu DRAFT trước rồi kích hoạt ACTIVE ngay theo nghiệp vụ.
        assertEquals(List.of(RentalContractStatus.DRAFT, RentalContractStatus.ACTIVE), savedStatuses);
        RentalContract firstSave = savedContracts.get(0);
        assertSame(room, firstSave.getRoom());
        assertSame(renter, firstSave.getRenter());
        assertEquals(room.getPrice(), firstSave.getMonthlyPrice());
        assertEquals(room.getDeposit(), firstSave.getDeposit());
        assertNotNull(firstSave.getStartDate());
        assertNotNull(firstSave.getTerms());
    }

    @Test
    void updateRentalRequestStatus_acceptingRequestWithExistingContractSkipsCreation() {
        RentalRequest rentalRequest = requestWith(RentalRequestType.RENT, RentalRequestStatus.PENDING);
        RentalRequestResponse expected = response(RentalRequestType.RENT, "Muốn thuê",
                RentalRequestStatus.ACCEPTED);

        when(rentalRequestRepository.findById(11L)).thenReturn(Optional.of(rentalRequest));
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), anyString())).thenReturn(room);
        when(rentalRequestRepository.findByRoom_IdAndStatusAndIdNot(
                ROOM_ID, RentalRequestStatus.PENDING, 11L)).thenReturn(List.of());
        when(rentalRequestRepository.saveAndFlush(rentalRequest)).thenReturn(rentalRequest);
        when(rentalRequestMapper.toResponse(rentalRequest)).thenReturn(expected);
        when(rentalContractRepository.existsCurrentByRentalRequest_Id(11L)).thenReturn(true);

        rentalRequestService.updateRentalRequestStatus(
                OWNER_ID, 11L, new UpdateRentalRequestStatusRequest("ACCEPTED"));

        verify(rentalContractRepository, never()).saveAndFlush(any(RentalContract.class));
    }

    @Test
    void updateRentalRequestStatus_acceptsViewingRequestWithoutChangingRoom() {
        RentalRequest rentalRequest = requestWith(RentalRequestType.VIEWING,
                RentalRequestStatus.PENDING);
        RentalRequestResponse expected = response(RentalRequestType.VIEWING, null,
                RentalRequestStatus.ACCEPTED);

        when(rentalRequestRepository.findById(11L)).thenReturn(Optional.of(rentalRequest));
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), anyString())).thenReturn(room);
        when(rentalRequestRepository.saveAndFlush(rentalRequest)).thenReturn(rentalRequest);
        when(rentalRequestMapper.toResponse(rentalRequest)).thenReturn(expected);

        RentalRequestResponse result = rentalRequestService.updateRentalRequestStatus(
                OWNER_ID, 11L, new UpdateRentalRequestStatusRequest(RentalRequestStatus.ACCEPTED));

        assertSame(expected, result);
        assertEquals(RentalRequestStatus.ACCEPTED, rentalRequest.getStatus());
        assertNotNull(rentalRequest.getUpdatedAt());
        verify(roomService, never()).updateRoomStatus(any(), any(), any());
        verify(rentalRequestRepository, never())
                .findByRoom_IdAndStatusAndIdNot(any(), any(), any());
    }

    @Test
    void updateRentalRequestStatus_rejectsPendingRequestWithoutChangingRoom() {
        RentalRequest rentalRequest = requestWith(RentalRequestType.RENT, RentalRequestStatus.PENDING);
        RentalRequestResponse expected = response(RentalRequestType.RENT, "Muốn thuê",
                RentalRequestStatus.REJECTED);

        when(rentalRequestRepository.findById(11L)).thenReturn(Optional.of(rentalRequest));
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), anyString())).thenReturn(room);
        when(rentalRequestRepository.saveAndFlush(rentalRequest)).thenReturn(rentalRequest);
        when(rentalRequestMapper.toResponse(rentalRequest)).thenReturn(expected);

        RentalRequestResponse result = rentalRequestService.updateRentalRequestStatus(
                OWNER_ID, 11L, new UpdateRentalRequestStatusRequest(RentalRequestStatus.REJECTED));

        assertSame(expected, result);
        assertEquals(RentalRequestStatus.REJECTED, rentalRequest.getStatus());
        assertNotNull(rentalRequest.getUpdatedAt());
        verify(roomService, never()).updateRoomStatus(any(), any(), any());
        verify(rentalRequestRepository, never())
                .findByRoom_IdAndStatusAndIdNot(any(), any(), any());
    }

    @Test
    void updateRentalRequestStatus_rejectsUnknownRequest() {
        when(rentalRequestRepository.findById(11L)).thenReturn(Optional.empty());

        AppException exception = assertThrows(AppException.class,
                () -> rentalRequestService.updateRentalRequestStatus(
                        OWNER_ID, 11L,
                        new UpdateRentalRequestStatusRequest(RentalRequestStatus.ACCEPTED)));

        assertEquals(ErrorCode.RENTAL_REQUEST_NOT_FOUND, exception.getErrorCode());
        assertEquals(HttpStatus.NOT_FOUND, exception.getHttpStatus());
        verifyNoInteractions(roomService, rentalRequestMapper);
        verify(rentalRequestRepository, never()).saveAndFlush(any(RentalRequest.class));
    }

    @Test
    void updateRentalRequestStatus_rejectsRequestOwnedByAnotherOwner() {
        RentalRequest rentalRequest = requestWith(RentalRequestType.RENT, RentalRequestStatus.PENDING);

        when(rentalRequestRepository.findById(11L)).thenReturn(Optional.of(rentalRequest));
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), anyString()))
                .thenThrow(new AppException(ErrorCode.AUTH_FORBIDDEN,
                        "Bạn không có quyền xử lý yêu cầu thuê này.", HttpStatus.FORBIDDEN));

        AppException exception = assertThrows(AppException.class,
                () -> rentalRequestService.updateRentalRequestStatus(
                        OWNER_ID, 11L,
                        new UpdateRentalRequestStatusRequest(RentalRequestStatus.ACCEPTED)));

        assertEquals(ErrorCode.AUTH_FORBIDDEN, exception.getErrorCode());
        assertEquals(HttpStatus.FORBIDDEN, exception.getHttpStatus());
        verify(roomService, never()).updateRoomStatus(any(), any(), any());
        verify(rentalRequestRepository, never()).saveAndFlush(any(RentalRequest.class));
    }

    @Test
    void updateRentalRequestStatus_rejectsAlreadyHandledRequest() {
        RentalRequest rentalRequest = requestWith(RentalRequestType.RENT,
                RentalRequestStatus.ACCEPTED);

        when(rentalRequestRepository.findById(11L)).thenReturn(Optional.of(rentalRequest));
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), anyString())).thenReturn(room);

        AppException exception = assertThrows(AppException.class,
                () -> rentalRequestService.updateRentalRequestStatus(
                        OWNER_ID, 11L,
                        new UpdateRentalRequestStatusRequest(RentalRequestStatus.REJECTED)));

        assertEquals(ErrorCode.RENTAL_REQUEST_STATUS_UPDATE_CONFLICT, exception.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, exception.getHttpStatus());
        verify(roomService, never()).updateRoomStatus(any(), any(), any());
        verify(rentalRequestRepository, never()).saveAndFlush(any(RentalRequest.class));
    }

    @Test
    void updateRentalRequestStatus_rejectsRentAcceptanceWhenRoomIsNotAvailable() {
        RentalRequest rentalRequest = requestWith(RentalRequestType.RENT, RentalRequestStatus.PENDING);
        room.setStatus(RoomStatus.RENTED);

        when(rentalRequestRepository.findById(11L)).thenReturn(Optional.of(rentalRequest));
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), anyString())).thenReturn(room);

        AppException exception = assertThrows(AppException.class,
                () -> rentalRequestService.updateRentalRequestStatus(
                        OWNER_ID, 11L,
                        new UpdateRentalRequestStatusRequest(RentalRequestStatus.ACCEPTED)));

        assertEquals(ErrorCode.RENTAL_REQUEST_ROOM_NOT_AVAILABLE, exception.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, exception.getHttpStatus());
        verify(roomService, never()).updateRoomStatus(any(), any(), any());
        verify(rentalRequestRepository, never()).saveAndFlush(any(RentalRequest.class));
    }

    @Test
    void updateRentalRequestStatus_returnsCurrentRequestWhenStatusIsUnchanged() {
        RentalRequest rentalRequest = requestWith(RentalRequestType.RENT,
                RentalRequestStatus.ACCEPTED);
        RentalRequestResponse expected = response(RentalRequestType.RENT, "Muốn thuê",
                RentalRequestStatus.ACCEPTED);

        when(rentalRequestRepository.findById(11L)).thenReturn(Optional.of(rentalRequest));
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), anyString())).thenReturn(room);
        when(rentalRequestMapper.toResponse(rentalRequest)).thenReturn(expected);

        RentalRequestResponse result = rentalRequestService.updateRentalRequestStatus(
                OWNER_ID, 11L, new UpdateRentalRequestStatusRequest(RentalRequestStatus.ACCEPTED));

        assertSame(expected, result);
        verify(roomService, never()).updateRoomStatus(any(), any(), any());
        verify(rentalRequestRepository, never()).saveAndFlush(any(RentalRequest.class));
    }

    @Test
    void updateRentalRequestStatus_rejectsInvalidStatusViaValidatorGuard() {
        RentalRequest rentalRequest = requestWith(RentalRequestType.RENT, RentalRequestStatus.PENDING);

        when(rentalRequestRepository.findById(11L)).thenReturn(Optional.of(rentalRequest));
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), anyString())).thenReturn(room);

        AppException exception = assertThrows(AppException.class,
                () -> rentalRequestService.updateRentalRequestStatus(
                        OWNER_ID, 11L,
                        new UpdateRentalRequestStatusRequest("CANCELLED")));

        assertEquals(ErrorCode.VALIDATION_FAILED, exception.getErrorCode());
        assertEquals(HttpStatus.BAD_REQUEST, exception.getHttpStatus());
        verify(roomService, never()).updateRoomStatus(any(), any(), any());
        verify(rentalRequestRepository, never()).saveAndFlush(any(RentalRequest.class));
    }

    @Test
    void confirmRental_marksViewingRequestRoomRentedAndRejectsCompetingRequests() {
        RentalRequest rentalRequest = requestWith(RentalRequestType.VIEWING,
                RentalRequestStatus.ACCEPTED);
        RentalRequest competingRequest = requestWith(RentalRequestType.RENT,
                RentalRequestStatus.PENDING);
        competingRequest.setId(12L);
        RentalRequestResponse expected = response(RentalRequestType.VIEWING, "Muốn thuê",
                RentalRequestStatus.ACCEPTED);

        when(rentalRequestRepository.findById(11L)).thenReturn(Optional.of(rentalRequest));
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), anyString())).thenReturn(room);
        when(rentalRequestRepository.findByRoom_IdAndStatusAndIdNot(
                ROOM_ID, RentalRequestStatus.PENDING, 11L))
                .thenReturn(List.of(competingRequest));
        when(rentalRequestRepository.saveAndFlush(rentalRequest)).thenReturn(rentalRequest);
        when(rentalRequestMapper.toResponse(rentalRequest)).thenReturn(expected);

        RentalRequestResponse result = rentalRequestService.confirmRental(OWNER_ID, 11L);

        assertSame(expected, result);
        assertNotNull(rentalRequest.getUpdatedAt());
        verify(roomService).updateRoomStatus(OWNER_ID, ROOM_ID,
                new UpdateRoomStatusRequest(RoomStatus.RENTED));
        assertEquals(RentalRequestStatus.REJECTED, competingRequest.getStatus());
        assertNotNull(competingRequest.getUpdatedAt());
        verify(rentalRequestRepository).saveAll(List.of(competingRequest));
        verify(rentalRequestRepository).saveAndFlush(rentalRequest);
    }

    @Test
    void confirmRental_rejectsRequestsThatAreNotViewings() {
        RentalRequest rentalRequest = requestWith(RentalRequestType.RENT,
                RentalRequestStatus.ACCEPTED);

        when(rentalRequestRepository.findById(11L)).thenReturn(Optional.of(rentalRequest));
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), anyString())).thenReturn(room);

        AppException exception = assertThrows(AppException.class,
                () -> rentalRequestService.confirmRental(OWNER_ID, 11L));

        assertEquals(ErrorCode.VALIDATION_FAILED, exception.getErrorCode());
        assertEquals(HttpStatus.BAD_REQUEST, exception.getHttpStatus());
        verify(roomService, never()).updateRoomStatus(any(), any(), any());
        verify(rentalRequestRepository, never()).saveAndFlush(any(RentalRequest.class));
    }

    @Test
    void confirmRental_rejectsViewingRequestThatIsNotAccepted() {
        RentalRequest rentalRequest = requestWith(RentalRequestType.VIEWING,
                RentalRequestStatus.PENDING);

        when(rentalRequestRepository.findById(11L)).thenReturn(Optional.of(rentalRequest));
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), anyString())).thenReturn(room);

        AppException exception = assertThrows(AppException.class,
                () -> rentalRequestService.confirmRental(OWNER_ID, 11L));

        assertEquals(ErrorCode.RENTAL_REQUEST_STATUS_UPDATE_CONFLICT,
                exception.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, exception.getHttpStatus());
        verify(roomService, never()).updateRoomStatus(any(), any(), any());
        verify(rentalRequestRepository, never()).saveAndFlush(any(RentalRequest.class));
    }

    @Test
    void confirmRental_rejectsUnavailableRoom() {
        RentalRequest rentalRequest = requestWith(RentalRequestType.VIEWING,
                RentalRequestStatus.ACCEPTED);
        room.setStatus(RoomStatus.UNAVAILABLE);

        when(rentalRequestRepository.findById(11L)).thenReturn(Optional.of(rentalRequest));
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), anyString())).thenReturn(room);

        AppException exception = assertThrows(AppException.class,
                () -> rentalRequestService.confirmRental(OWNER_ID, 11L));

        assertEquals(ErrorCode.RENTAL_REQUEST_ROOM_NOT_AVAILABLE, exception.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, exception.getHttpStatus());
        verify(roomService, never()).updateRoomStatus(any(), any(), any());
        verify(rentalRequestRepository, never()).saveAndFlush(any(RentalRequest.class));
    }

    @Test
    void confirmRental_returnsCurrentRequestWhenRoomIsAlreadyRented() {
        RentalRequest rentalRequest = requestWith(RentalRequestType.VIEWING,
                RentalRequestStatus.ACCEPTED);
        room.setStatus(RoomStatus.RENTED);
        RentalRequestResponse expected = response(RentalRequestType.VIEWING, "Muốn thuê",
                RentalRequestStatus.ACCEPTED);

        when(rentalRequestRepository.findById(11L)).thenReturn(Optional.of(rentalRequest));
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), anyString())).thenReturn(room);
        when(rentalRequestMapper.toResponse(rentalRequest)).thenReturn(expected);

        RentalRequestResponse result = rentalRequestService.confirmRental(OWNER_ID, 11L);

        assertSame(expected, result);
        verify(roomService, never()).updateRoomStatus(any(), any(), any());
        verify(rentalRequestRepository, never()).saveAndFlush(any(RentalRequest.class));
    }

    @Test
    void cancelRentalRequest_cancelsPendingRequestOwnedByRenter() {
        RentalRequest rentalRequest = requestWith(RentalRequestType.RENT,
                RentalRequestStatus.PENDING);
        RentalRequestResponse expected = response(RentalRequestType.RENT, "Muốn thuê",
                RentalRequestStatus.CANCELLED);

        when(rentalRequestRepository.findById(11L)).thenReturn(Optional.of(rentalRequest));
        when(rentalRequestRepository.saveAndFlush(rentalRequest)).thenReturn(rentalRequest);
        when(rentalRequestMapper.toResponse(rentalRequest)).thenReturn(expected);

        RentalRequestResponse result = rentalRequestService.cancelRentalRequest(RENTER_ID, 11L);

        assertSame(expected, result);
        assertEquals(RentalRequestStatus.CANCELLED, rentalRequest.getStatus());
        assertNotNull(rentalRequest.getUpdatedAt());
        verify(rentalRequestRepository).saveAndFlush(rentalRequest);
        verifyNoInteractions(roomService);
    }

    @Test
    void cancelRentalRequest_rejectsUnknownRequest() {
        when(rentalRequestRepository.findById(11L)).thenReturn(Optional.empty());

        AppException exception = assertThrows(AppException.class,
                () -> rentalRequestService.cancelRentalRequest(RENTER_ID, 11L));

        assertEquals(ErrorCode.RENTAL_REQUEST_NOT_FOUND, exception.getErrorCode());
        assertEquals(HttpStatus.NOT_FOUND, exception.getHttpStatus());
        verify(rentalRequestRepository, never()).saveAndFlush(any(RentalRequest.class));
        verifyNoInteractions(roomService, rentalRequestMapper);
    }

    @Test
    void cancelRentalRequest_rejectsRequestOwnedByAnotherRenter() {
        RentalRequest rentalRequest = requestWith(RentalRequestType.RENT,
                RentalRequestStatus.PENDING);

        when(rentalRequestRepository.findById(11L)).thenReturn(Optional.of(rentalRequest));

        AppException exception = assertThrows(AppException.class,
                () -> rentalRequestService.cancelRentalRequest(RENTER_ID + 1, 11L));

        assertEquals(ErrorCode.AUTH_FORBIDDEN, exception.getErrorCode());
        assertEquals(HttpStatus.FORBIDDEN, exception.getHttpStatus());
        assertEquals(RentalRequestStatus.PENDING, rentalRequest.getStatus());
        verify(rentalRequestRepository, never()).saveAndFlush(any(RentalRequest.class));
        verifyNoInteractions(roomService, rentalRequestMapper);
    }

    @Test
    void cancelRentalRequest_rejectsRequestThatIsNotPending() {
        RentalRequest rentalRequest = requestWith(RentalRequestType.RENT,
                RentalRequestStatus.ACCEPTED);

        when(rentalRequestRepository.findById(11L)).thenReturn(Optional.of(rentalRequest));

        AppException exception = assertThrows(AppException.class,
                () -> rentalRequestService.cancelRentalRequest(RENTER_ID, 11L));

        assertEquals(ErrorCode.RENTAL_REQUEST_STATUS_UPDATE_CONFLICT,
                exception.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, exception.getHttpStatus());
        assertEquals(RentalRequestStatus.ACCEPTED, rentalRequest.getStatus());
        verify(rentalRequestRepository, never()).saveAndFlush(any(RentalRequest.class));
        verifyNoInteractions(roomService, rentalRequestMapper);
    }

    @Test
    void countUnread_returnsAllPendingForOwnerRegardlessOfReadState() {
        when(rentalRequestRepository.countByRoom_Hostel_Owner_IdAndStatus(
                OWNER_ID, RentalRequestStatus.PENDING)).thenReturn(3L);

        assertEquals(3L, rentalRequestService.countUnread(OWNER_ID, "OWNER"));
        verify(rentalRequestRepository)
                .countByRoom_Hostel_Owner_IdAndStatus(
                        OWNER_ID, RentalRequestStatus.PENDING);
        verify(rentalRequestRepository, never())
                .countByRoom_Hostel_Owner_IdAndStatusAndReadFalse(any(), any());
    }

    @Test
    void countUnread_returnsPendingRequestsForRenter() {
        when(rentalRequestRepository.countByRenter_IdAndStatus(
                RENTER_ID, RentalRequestStatus.PENDING)).thenReturn(2L);

        assertEquals(2L, rentalRequestService.countUnread(RENTER_ID, "RENTER"));
        verify(rentalRequestRepository).countByRenter_IdAndStatus(
                RENTER_ID, RentalRequestStatus.PENDING);
    }

    @Test
    void getPendingSummary_returnsOwnerPendingTotals() {
        when(rentalRequestRepository.countByRoom_Hostel_Owner_IdAndStatus(
                OWNER_ID, RentalRequestStatus.PENDING)).thenReturn(4L);
        when(rentalRequestRepository
                .countByRoom_Hostel_Owner_IdAndStatusAndRequestType(
                        OWNER_ID, RentalRequestStatus.PENDING,
                        RentalRequestType.MOVE_OUT)).thenReturn(1L);

        RentalRequestPendingSummary summary =
                rentalRequestService.getPendingSummary(OWNER_ID, "OWNER");

        assertEquals(4L, summary.total());
        assertEquals(1L, summary.moveOut());
    }

    @Test
    void getPendingSummary_returnsRenterPendingTotals() {
        when(rentalRequestRepository.countByRenter_IdAndStatus(
                RENTER_ID, RentalRequestStatus.PENDING)).thenReturn(2L);
        when(rentalRequestRepository.countByRenter_IdAndStatusAndRequestType(
                RENTER_ID, RentalRequestStatus.PENDING,
                RentalRequestType.MOVE_OUT)).thenReturn(1L);

        RentalRequestPendingSummary summary =
                rentalRequestService.getPendingSummary(RENTER_ID, "RENTER");

        assertEquals(2L, summary.total());
        assertEquals(1L, summary.moveOut());
    }

    @Test
    void markAllRead_marksOwnerRequestsAsRead() {
        when(rentalRequestRepository.markAllReadByOwnerId(OWNER_ID)).thenReturn(2);

        rentalRequestService.markAllRead(OWNER_ID, "OWNER");

        verify(rentalRequestRepository).markAllReadByOwnerId(OWNER_ID);
    }

    @Test
    void markAllRead_doesNothingForRenter() {
        rentalRequestService.markAllRead(RENTER_ID, "RENTER");

        verify(rentalRequestRepository, never()).markAllReadByOwnerId(any());
    }

    private RentalRequest requestWith(String requestType, String status) {
        RentalRequest rentalRequest = new RentalRequest();
        rentalRequest.setId(11L);
        rentalRequest.setRoom(room);
        rentalRequest.setRenter(renter);
        rentalRequest.setRequestType(requestType);
        rentalRequest.setStatus(status);
        rentalRequest.setNote("Muốn thuê");
        rentalRequest.setSentAt(LocalDateTime.of(2026, 10, 31, 9, 0));
        return rentalRequest;
    }

    private Page<RentalRequest> requestPage(RentalRequest rentalRequest) {
        return new PageImpl<>(List.of(rentalRequest), PageRequest.of(0, 9), 1);
    }

    private RentalRequestResponse response(String requestType, String note) {
        return response(requestType, note, RentalRequestStatus.PENDING);
    }

    private RentalRequestResponse response(String requestType, String note, String status) {
        return new RentalRequestResponse(
                11L,
                ROOM_ID,
                "Phòng 101",
                "Nhà trọ An",
                5L,
                RENTER_ID,
                "Nguyễn Văn An",
                requestType,
                status,
                room.getStatus(),
                room.getPrice(),
                room.getDeposit(),
                note,
                LocalDateTime.of(2026, 10, 31, 9, 0),
                null);
    }

    /* ================= Yêu cầu trả phòng (MOVE_OUT) ================= */

    private RentalContract activeContract;

    private void givenActiveContract() {
        activeContract = new RentalContract();
        activeContract.setId(41L);
        activeContract.setRoom(room);
        activeContract.setRenter(renter);
        activeContract.setOwner(owner);
        activeContract.setStartDate(LocalDateTime.now().minusMonths(4));
        activeContract.setStatus(RentalContractStatus.ACTIVE);
        when(rentalContractRepository.findByRenter_IdAndRoom_IdAndStatus(
                RENTER_ID, ROOM_ID, RentalContractStatus.ACTIVE))
                .thenReturn(Optional.of(activeContract));
    }

    @Test
    void createMoveOutRequest_savesPendingRequestForActiveTenant() {
        givenActiveContract();
        CreateRentalRequest request = new CreateRentalRequest(ROOM_ID, "move_out",
                "Xin trả phòng cuối tháng.");
        RentalRequestResponse expected = response(RentalRequestType.MOVE_OUT, "Xin trả phòng cuối tháng.");

        when(userRepository.findById(RENTER_ID)).thenReturn(Optional.of(renter));
        when(rentalRequestRepository.saveAndFlush(any(RentalRequest.class)))
                .thenAnswer(invocation -> {
                    RentalRequest saved = invocation.getArgument(0);
                    saved.setId(55L);
                    return saved;
                });
        when(rentalRequestMapper.toResponse(any(RentalRequest.class))).thenReturn(expected);

        RentalRequestResponse result = rentalRequestService.createRentalRequest(RENTER_ID, request);

        assertSame(expected, result);
        ArgumentCaptor<RentalRequest> captor = ArgumentCaptor.forClass(RentalRequest.class);
        verify(rentalRequestRepository).saveAndFlush(captor.capture());
        assertEquals(RentalRequestType.MOVE_OUT, captor.getValue().getRequestType());
        assertEquals(RentalRequestStatus.PENDING, captor.getValue().getStatus());
        verify(notificationService).notify(
                OWNER_ID,
                "MOVE_OUT_REQUESTED",
                "Nguyễn Văn An yêu cầu trả trọ Phòng 101 (Nhà trọ An).",
                "RENTAL_REQUEST",
                55L);
    }

    @Test
    void createMoveOutRequest_rejectsWhenNoActiveContract() {
        when(rentalContractRepository.findByRenter_IdAndRoom_IdAndStatus(
                RENTER_ID, ROOM_ID, RentalContractStatus.ACTIVE)).thenReturn(Optional.empty());
        when(userRepository.findById(RENTER_ID)).thenReturn(Optional.of(renter));

        AppException exception = assertThrows(AppException.class,
                () -> rentalRequestService.createRentalRequest(RENTER_ID,
                        new CreateRentalRequest(ROOM_ID, "move_out", null)));

        assertEquals(ErrorCode.RENTAL_REQUEST_ROOM_NOT_AVAILABLE, exception.getErrorCode());
        assertEquals(HttpStatus.BAD_REQUEST, exception.getHttpStatus());
    }

    @Test
    void approvingMoveOutRequest_terminatesActiveContractAndReleasesRoom() {
        RentalRequest moveOutRequest = new RentalRequest();
        moveOutRequest.setId(55L);
        moveOutRequest.setRoom(room);
        moveOutRequest.setRenter(renter);
        moveOutRequest.setRequestType(RentalRequestType.MOVE_OUT);
        moveOutRequest.setStatus(RentalRequestStatus.PENDING);

        when(rentalRequestRepository.findById(55L)).thenReturn(Optional.of(moveOutRequest));
        when(roomService.getOwnedRoom(OWNER_ID, ROOM_ID,
                "Bạn không có quyền xử lý yêu cầu thuê này.")).thenReturn(room);
        when(rentalRequestRepository.saveAndFlush(any(RentalRequest.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(rentalRequestMapper.toResponse(any(RentalRequest.class)))
                .thenReturn(response(RentalRequestType.MOVE_OUT, "Xin trả phòng cuối tháng."));
        givenActiveContract();
        when(rentalContractRepository.findByRoom_IdAndStatus(ROOM_ID,
                RentalContractStatus.ACTIVE)).thenReturn(Optional.of(activeContract));

        RoomTenantAssignment assignment = new RoomTenantAssignment();
        assignment.setId(77L);
        assignment.setRoom(room);
        assignment.setStatus("ACTIVE");
        when(roomTenantAssignmentRepository
                .findByRoom_IdAndStatusOrderByCreatedAtAscIdAsc(ROOM_ID, "ACTIVE"))
                .thenReturn(List.of(assignment));
        when(roomTenantAssignmentRepository.save(any(RoomTenantAssignment.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        rentalRequestService.updateRentalRequestStatus(OWNER_ID, 55L,
                new UpdateRentalRequestStatusRequest(RentalRequestStatus.ACCEPTED));

        ArgumentCaptor<RentalContract> contractCaptor = ArgumentCaptor.forClass(RentalContract.class);
        verify(rentalContractRepository).saveAndFlush(contractCaptor.capture());
        assertEquals(RentalContractStatus.TERMINATED, contractCaptor.getValue().getStatus());
        assertNotNull(contractCaptor.getValue().getEndedAt());
        verify(roomService).releaseRoomAfterContractCancelled(ROOM_ID);
        assertEquals("ENDED", assignment.getStatus());
        assertNotNull(assignment.getEndedAt());
        verify(notificationService).notify(
                RENTER_ID,
                "MOVE_OUT_ACCEPTED",
                "Chủ trọ đã duyệt yêu cầu trả trọ Phòng 101. Tin đăng phòng đã được mở lại.",
                "RENTAL_REQUEST",
                55L);
    }

    @Test
    void approvingMoveOutRequest_failsWhenNoActiveContract() {
        RentalRequest moveOutRequest = new RentalRequest();
        moveOutRequest.setId(55L);
        moveOutRequest.setRoom(room);
        moveOutRequest.setRenter(renter);
        moveOutRequest.setRequestType(RentalRequestType.MOVE_OUT);
        moveOutRequest.setStatus(RentalRequestStatus.PENDING);
        when(rentalRequestRepository.findById(55L)).thenReturn(Optional.of(moveOutRequest));
        when(roomService.getOwnedRoom(OWNER_ID, ROOM_ID,
                "Bạn không có quyền xử lý yêu cầu thuê này.")).thenReturn(room);
        when(rentalContractRepository.findByRoom_IdAndStatus(ROOM_ID,
                RentalContractStatus.ACTIVE)).thenReturn(Optional.empty());

        AppException exception = assertThrows(AppException.class,
                () -> rentalRequestService.updateRentalRequestStatus(OWNER_ID, 55L,
                        new UpdateRentalRequestStatusRequest(RentalRequestStatus.ACCEPTED)));

        assertEquals(ErrorCode.RENTAL_CONTRACT_NOT_FOUND, exception.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, exception.getHttpStatus());
    }
}
