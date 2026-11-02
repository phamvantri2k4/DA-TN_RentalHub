package rentalhub_be.services.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import rentalhub_be.common.constant.RentalContractStatus;
import rentalhub_be.common.constant.RentalRequestStatus;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.dto.contracts.CreateContractRequest;
import rentalhub_be.dto.contracts.RentalContractResponse;
import rentalhub_be.entities.Hostel;
import rentalhub_be.entities.RentalContract;
import rentalhub_be.entities.RentalRequest;
import rentalhub_be.entities.Room;
import rentalhub_be.entities.User;
import rentalhub_be.mapper.RentalContractMapper;
import rentalhub_be.repository.RentalContractRepository;
import rentalhub_be.repository.RentalRequestRepository;
import rentalhub_be.services.RoomService;

class RentalContractServiceImplTest {

    private static final Long OWNER_ID = 7L;
    private static final Long RENTER_ID = 3L;
    private static final Long REQUEST_ID = 11L;

    private RentalContractRepository rentalContractRepository;
    private RentalRequestRepository rentalRequestRepository;
    private RoomService roomService;
    private RentalContractMapper rentalContractMapper;
    private RentalContractServiceImpl rentalContractService;

    private RentalRequest rentalRequest;
    private Room room;

    @BeforeEach
    void setUp() {
        rentalContractRepository = mock(RentalContractRepository.class);
        rentalRequestRepository = mock(RentalRequestRepository.class);
        roomService = mock(RoomService.class);
        rentalContractMapper = mock(RentalContractMapper.class);
        rentalContractService = new RentalContractServiceImpl(
                rentalContractRepository, rentalRequestRepository, roomService,
                rentalContractMapper);

        User renter = new User();
        renter.setId(RENTER_ID);
        renter.setFullName("Nguyễn Văn Dev");

        User owner = new User();
        owner.setId(OWNER_ID);
        owner.setFullName("Chủ trọ An");

        Hostel hostel = new Hostel();
        hostel.setId(5L);
        hostel.setName("Nhà trọ An");
        hostel.setOwner(owner);

        room = new Room();
        room.setId(9L);
        room.setName("Phòng 101");
        room.setHostel(hostel);
        room.setStatus("AVAILABLE");
        room.setPrice(new BigDecimal("3500000"));
        room.setDeposit(new BigDecimal("7000000"));

        rentalRequest = new RentalRequest();
        rentalRequest.setId(REQUEST_ID);
        rentalRequest.setRoom(room);
        rentalRequest.setRenter(renter);
        rentalRequest.setStatus(RentalRequestStatus.ACCEPTED);
    }

    private CreateContractRequest createRequest() {
        return new CreateContractRequest(
                REQUEST_ID,
                LocalDateTime.now().plusDays(1),
                LocalDateTime.now().plusMonths(12),
                new BigDecimal("3500000"),
                new BigDecimal("7000000"),
                5,
                "Thuê theo tháng, thanh toán trước ngày 5 hàng tháng.");
    }

    private RentalContractResponse expectedResponse() {
        return new RentalContractResponse(
                1L, REQUEST_ID, 9L, "Phòng 101", "Nhà trọ An", "123 Đường Cầu Giấy",
                OWNER_ID, "Chủ trọ An", "0900000000", "owner@example.com",
                RENTER_ID, "Nguyễn Văn Dev", "0911111111", "renter@example.com",
                LocalDateTime.now().plusDays(1), LocalDateTime.now().plusMonths(12),
                new BigDecimal("3500000"), new BigDecimal("7000000"), 5,
                "Thuê theo tháng, thanh toán trước ngày 5 hàng tháng.",
                RentalContractStatus.DRAFT, LocalDateTime.now(), null);
    }

    @Test
    void createContract_createsDraftContractForAcceptedRequest() {
        CreateContractRequest request = createRequest();
        RentalContractResponse expected = expectedResponse();

        when(rentalRequestRepository.findById(REQUEST_ID)).thenReturn(Optional.of(rentalRequest));
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(9L), anyString())).thenReturn(room);
        when(rentalContractRepository.existsByRentalRequest_Id(REQUEST_ID)).thenReturn(false);
        when(rentalContractRepository.saveAndFlush(anyContract())).thenAnswer(invocation -> {
            RentalContract contract = invocation.getArgument(0);
            contract.setId(1L);
            return contract;
        });
        when(rentalContractMapper.toResponse(anyContract())).thenReturn(expected);

        RentalContractResponse result = rentalContractService.createContract(OWNER_ID, request);

        assertSame(expected, result);
        verify(rentalContractRepository).saveAndFlush(anyContract());
    }

    private static RentalContract anyContract() {
        return org.mockito.ArgumentMatchers.any(RentalContract.class);
    }

    @Test
    void createContract_setsDraftStatusAndSnapshotParties() {
        CreateContractRequest request = createRequest();

        when(rentalRequestRepository.findById(REQUEST_ID)).thenReturn(Optional.of(rentalRequest));
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(9L), anyString())).thenReturn(room);
        when(rentalContractRepository.existsByRentalRequest_Id(REQUEST_ID)).thenReturn(false);
        when(rentalContractRepository.saveAndFlush(anyContract())).thenAnswer(invocation -> {
            RentalContract contract = invocation.getArgument(0);
            contract.setId(1L);
            return contract;
        });
        when(rentalContractMapper.toResponse(anyContract())).thenReturn(expectedResponse());

        rentalContractService.createContract(OWNER_ID, request);

        org.mockito.ArgumentCaptor<RentalContract> captor =
                org.mockito.ArgumentCaptor.forClass(RentalContract.class);
        verify(rentalContractRepository).saveAndFlush(captor.capture());
        RentalContract saved = captor.getValue();
        assertEquals(RentalContractStatus.DRAFT, saved.getStatus());
        assertEquals(OWNER_ID, saved.getOwner().getId());
        assertEquals(RENTER_ID, saved.getRenter().getId());
        assertEquals(9L, saved.getRoom().getId());
        assertEquals(REQUEST_ID, saved.getRentalRequest().getId());
    }

    @Test
    void createContract_rejectsUnknownRequest() {
        CreateContractRequest request = createRequest();
        when(rentalRequestRepository.findById(REQUEST_ID)).thenReturn(Optional.empty());

        AppException exception = assertThrows(AppException.class,
                () -> rentalContractService.createContract(OWNER_ID, request));

        assertEquals(ErrorCode.RENTAL_REQUEST_NOT_FOUND, exception.getErrorCode());
        assertEquals(HttpStatus.NOT_FOUND, exception.getHttpStatus());
        verify(rentalContractRepository, never()).saveAndFlush(anyContract());
        verifyNoInteractions(roomService, rentalContractMapper);
    }

    @Test
    void createContract_rejectsRequestThatIsNotAccepted() {
        CreateContractRequest request = createRequest();
        rentalRequest.setStatus(RentalRequestStatus.PENDING);

        when(rentalRequestRepository.findById(REQUEST_ID)).thenReturn(Optional.of(rentalRequest));

        AppException exception = assertThrows(AppException.class,
                () -> rentalContractService.createContract(OWNER_ID, request));

        assertEquals(ErrorCode.RENTAL_CONTRACT_CREATE_CONFLICT, exception.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, exception.getHttpStatus());
        verify(rentalContractRepository, never()).saveAndFlush(anyContract());
        verifyNoInteractions(roomService, rentalContractMapper);
    }

    @Test
    void createContract_rejectsRequestOwnedByAnotherOwner() {
        CreateContractRequest request = createRequest();

        when(rentalRequestRepository.findById(REQUEST_ID)).thenReturn(Optional.of(rentalRequest));
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(9L), anyString()))
                .thenThrow(new AppException(ErrorCode.AUTH_FORBIDDEN,
                        "Bạn không có quyền tạo hợp đồng cho phòng này.", HttpStatus.FORBIDDEN));

        AppException exception = assertThrows(AppException.class,
                () -> rentalContractService.createContract(OWNER_ID, request));

        assertEquals(ErrorCode.AUTH_FORBIDDEN, exception.getErrorCode());
        assertEquals(HttpStatus.FORBIDDEN, exception.getHttpStatus());
        verify(rentalContractRepository, never()).saveAndFlush(anyContract());
        verifyNoInteractions(rentalContractMapper);
    }

    @Test
    void createContract_rejectsDuplicateContractForSameRequest() {
        CreateContractRequest request = createRequest();

        when(rentalRequestRepository.findById(REQUEST_ID)).thenReturn(Optional.of(rentalRequest));
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(9L), anyString())).thenReturn(room);
        when(rentalContractRepository.existsByRentalRequest_Id(REQUEST_ID)).thenReturn(true);

        AppException exception = assertThrows(AppException.class,
                () -> rentalContractService.createContract(OWNER_ID, request));

        assertEquals(ErrorCode.RENTAL_CONTRACT_ALREADY_EXISTS, exception.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, exception.getHttpStatus());
        verify(rentalContractRepository, never()).saveAndFlush(anyContract());
        verifyNoInteractions(rentalContractMapper);
    }

    @Test
    void createContract_rejectsEndDateBeforeStartDate() {
        CreateContractRequest request = new CreateContractRequest(
                REQUEST_ID,
                LocalDateTime.now().plusDays(1),
                LocalDateTime.now().minusDays(1),
                new BigDecimal("3500000"),
                new BigDecimal("7000000"),
                5,
                "Điều khoản");

        when(rentalRequestRepository.findById(REQUEST_ID)).thenReturn(Optional.of(rentalRequest));
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(9L), anyString())).thenReturn(room);
        when(rentalContractRepository.existsByRentalRequest_Id(REQUEST_ID)).thenReturn(false);

        AppException exception = assertThrows(AppException.class,
                () -> rentalContractService.createContract(OWNER_ID, request));

        assertEquals(ErrorCode.VALIDATION_FAILED, exception.getErrorCode());
        assertEquals(HttpStatus.BAD_REQUEST, exception.getHttpStatus());
        verify(rentalContractRepository, never()).saveAndFlush(anyContract());
        verifyNoInteractions(rentalContractMapper);
    }

    @Test
    void createContract_mapsDataIntegrityViolationToConflict() {
        CreateContractRequest request = createRequest();

        when(rentalRequestRepository.findById(REQUEST_ID)).thenReturn(Optional.of(rentalRequest));
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(9L), anyString())).thenReturn(room);
        when(rentalContractRepository.existsByRentalRequest_Id(REQUEST_ID)).thenReturn(false);
        when(rentalContractRepository.saveAndFlush(anyContract()))
                .thenThrow(new DataIntegrityViolationException("UQ_RentalContracts_RentalRequestId"));

        AppException exception = assertThrows(AppException.class,
                () -> rentalContractService.createContract(OWNER_ID, request));

        assertEquals(ErrorCode.RENTAL_CONTRACT_ALREADY_EXISTS, exception.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, exception.getHttpStatus());
        verifyNoInteractions(rentalContractMapper);
    }

    @Test
    void createContract_allowsNullEndDateAndPaymentDueDay() {
        CreateContractRequest request = new CreateContractRequest(
                REQUEST_ID,
                LocalDateTime.now().plusDays(1),
                null,
                new BigDecimal("3500000"),
                new BigDecimal("7000000"),
                null,
                "Thuê không xác định thời hạn.");

        when(rentalRequestRepository.findById(REQUEST_ID)).thenReturn(Optional.of(rentalRequest));
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(9L), anyString())).thenReturn(room);
        when(rentalContractRepository.existsByRentalRequest_Id(REQUEST_ID)).thenReturn(false);
        when(rentalContractRepository.saveAndFlush(anyContract())).thenAnswer(invocation -> {
            RentalContract contract = invocation.getArgument(0);
            contract.setId(1L);
            return contract;
        });
        when(rentalContractMapper.toResponse(anyContract())).thenReturn(expectedResponse());

        RentalContractResponse result = rentalContractService.createContract(OWNER_ID, request);

        assertNotNull(result);
        org.mockito.ArgumentCaptor<RentalContract> captor =
                org.mockito.ArgumentCaptor.forClass(RentalContract.class);
        verify(rentalContractRepository).saveAndFlush(captor.capture());
        assertNull(captor.getValue().getEndDate());
        assertNull(captor.getValue().getPaymentDueDay());
    }

    @Test
    void createContract_blankTermsFallsBackToSystemTemplate() {
        CreateContractRequest request = new CreateContractRequest(
                REQUEST_ID,
                LocalDateTime.now().plusDays(1),
                null,
                new BigDecimal("3500000"),
                new BigDecimal("7000000"),
                null,
                "   ");

        when(rentalRequestRepository.findById(REQUEST_ID)).thenReturn(Optional.of(rentalRequest));
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(9L), anyString())).thenReturn(room);
        when(rentalContractRepository.existsByRentalRequest_Id(REQUEST_ID)).thenReturn(false);
        when(rentalContractRepository.saveAndFlush(anyContract())).thenAnswer(invocation -> invocation.getArgument(0));
        when(rentalContractMapper.toResponse(anyContract())).thenReturn(expectedResponse());

        rentalContractService.createContract(OWNER_ID, request);

        org.mockito.ArgumentCaptor<RentalContract> captor =
                org.mockito.ArgumentCaptor.forClass(RentalContract.class);
        verify(rentalContractRepository).saveAndFlush(captor.capture());
        String terms = captor.getValue().getTerms();
        assertNotNull(terms);
        assertEquals(true, terms.contains("Căn cứ vào nhu cầu và khả năng của hai bên"));
        assertEquals(true, terms.contains("BÊN CHO THUÊ (BÊN A)"));
        assertEquals(true, terms.contains("BÊN THUÊ (BÊN B)"));
        assertEquals(true, terms.contains("Phòng 101"));
        assertEquals(true, terms.contains("Nhà trọ An"));
        assertEquals(true, terms.contains("3.500.000"));
    }

    @Test
    void createContract_explicitTermsAreKeptAsIs() {
        CreateContractRequest request = new CreateContractRequest(
                REQUEST_ID,
                LocalDateTime.now().plusDays(1),
                null,
                new BigDecimal("3500000"),
                new BigDecimal("7000000"),
                null,
                "Điều khoản riêng theo thỏa thuận hai bên.");

        when(rentalRequestRepository.findById(REQUEST_ID)).thenReturn(Optional.of(rentalRequest));
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(9L), anyString())).thenReturn(room);
        when(rentalContractRepository.existsByRentalRequest_Id(REQUEST_ID)).thenReturn(false);
        when(rentalContractRepository.saveAndFlush(anyContract())).thenAnswer(invocation -> invocation.getArgument(0));
        when(rentalContractMapper.toResponse(anyContract())).thenReturn(expectedResponse());

        rentalContractService.createContract(OWNER_ID, request);

        org.mockito.ArgumentCaptor<RentalContract> captor =
                org.mockito.ArgumentCaptor.forClass(RentalContract.class);
        verify(rentalContractRepository).saveAndFlush(captor.capture());
        assertEquals("Điều khoản riêng theo thỏa thuận hai bên.", captor.getValue().getTerms());
    }

    @Test
    void getOrCreate_returnsExistingContractWithoutCreatingNewOne() {
        RentalContract existing = new RentalContract();
        existing.setId(1L);
        RentalContractResponse expected = expectedResponse();

        when(rentalRequestRepository.findById(REQUEST_ID)).thenReturn(Optional.of(rentalRequest));
        when(rentalContractRepository.findByRentalRequest_Id(REQUEST_ID))
                .thenReturn(Optional.of(existing));
        when(rentalContractMapper.toResponse(existing)).thenReturn(expected);

        RentalContractResponse result = rentalContractService.getOrCreateByRentalRequest(
                OWNER_ID, "OWNER", REQUEST_ID);

        assertSame(expected, result);
        verify(rentalContractRepository, never()).saveAndFlush(anyContract());
    }

    @Test
    void getOrCreate_createsDraftContractFromTemplateWhenMissing() {
        RentalContractResponse expected = expectedResponse();

        when(rentalRequestRepository.findById(REQUEST_ID)).thenReturn(Optional.of(rentalRequest));
        when(rentalContractRepository.findByRentalRequest_Id(REQUEST_ID))
                .thenReturn(Optional.empty());
        when(rentalContractRepository.saveAndFlush(anyContract())).thenAnswer(invocation -> {
            RentalContract contract = invocation.getArgument(0);
            contract.setId(1L);
            return contract;
        });
        when(rentalContractMapper.toResponse(anyContract())).thenReturn(expected);

        RentalContractResponse result = rentalContractService.getOrCreateByRentalRequest(
                OWNER_ID, "OWNER", REQUEST_ID);

        assertSame(expected, result);
        org.mockito.ArgumentCaptor<RentalContract> captor =
                org.mockito.ArgumentCaptor.forClass(RentalContract.class);
        verify(rentalContractRepository).saveAndFlush(captor.capture());
        RentalContract saved = captor.getValue();
        assertEquals(RentalContractStatus.DRAFT, saved.getStatus());
        assertEquals(room.getPrice(), saved.getMonthlyPrice());
        assertEquals(room.getDeposit(), saved.getDeposit());
        assertEquals(true, saved.getTerms().contains("Căn cứ vào nhu cầu và khả năng của hai bên"));
    }

    @Test
    void getOrCreate_letsRenterViewOwnContract() {
        RentalContract existing = new RentalContract();
        existing.setId(1L);
        RentalContractResponse expected = expectedResponse();

        when(rentalRequestRepository.findById(REQUEST_ID)).thenReturn(Optional.of(rentalRequest));
        when(rentalContractRepository.findByRentalRequest_Id(REQUEST_ID))
                .thenReturn(Optional.of(existing));
        when(rentalContractMapper.toResponse(existing)).thenReturn(expected);

        RentalContractResponse result = rentalContractService.getOrCreateByRentalRequest(
                RENTER_ID, "RENTER", REQUEST_ID);

        assertSame(expected, result);
        verify(roomService, never()).getOwnedRoom(any(), any(), anyString());
    }

    @Test
    void getOrCreate_rejectsRenterViewingOthersContract() {
        when(rentalRequestRepository.findById(REQUEST_ID)).thenReturn(Optional.of(rentalRequest));

        AppException exception = assertThrows(AppException.class,
                () -> rentalContractService.getOrCreateByRentalRequest(
                        RENTER_ID + 5, "RENTER", REQUEST_ID));

        assertEquals(ErrorCode.AUTH_FORBIDDEN, exception.getErrorCode());
        assertEquals(HttpStatus.FORBIDDEN, exception.getHttpStatus());
        verify(rentalContractRepository, never()).saveAndFlush(anyContract());
    }

    @Test
    void getOrCreate_rejectsCreatingContractForNonAcceptedRequest() {
        rentalRequest.setStatus(RentalRequestStatus.PENDING);

        when(rentalRequestRepository.findById(REQUEST_ID)).thenReturn(Optional.of(rentalRequest));
        when(rentalContractRepository.findByRentalRequest_Id(REQUEST_ID))
                .thenReturn(Optional.empty());

        AppException exception = assertThrows(AppException.class,
                () -> rentalContractService.getOrCreateByRentalRequest(
                        OWNER_ID, "OWNER", REQUEST_ID));

        assertEquals(ErrorCode.RENTAL_CONTRACT_CREATE_CONFLICT, exception.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, exception.getHttpStatus());
        verify(rentalContractRepository, never()).saveAndFlush(anyContract());
    }
}
