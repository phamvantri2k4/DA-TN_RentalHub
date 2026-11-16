package rentalhub_be.services.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import rentalhub_be.common.constant.RentalContractStatus;
import rentalhub_be.common.constant.RentalRequestStatus;
import rentalhub_be.common.constant.RentalRequestType;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.dto.contracts.CreateContractRequest;
import rentalhub_be.dto.contracts.RentalContractResponse;
import rentalhub_be.dto.contracts.UpdateContractRequest;
import rentalhub_be.dto.contracts.UpdateContractStatusRequest;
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
                RentalContractStatus.DRAFT, null, LocalDateTime.now(), null);
    }

    @Test
    void createContract_createsDraftContractForAcceptedRequest() {
        CreateContractRequest request = createRequest();
        RentalContractResponse expected = expectedResponse();

        when(rentalRequestRepository.findById(REQUEST_ID)).thenReturn(Optional.of(rentalRequest));
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(9L), anyString())).thenReturn(room);
        when(rentalContractRepository.existsCurrentByRentalRequest_Id(REQUEST_ID)).thenReturn(false);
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
        when(rentalContractRepository.existsCurrentByRentalRequest_Id(REQUEST_ID)).thenReturn(false);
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
        when(rentalContractRepository.existsCurrentByRentalRequest_Id(REQUEST_ID)).thenReturn(true);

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
        when(rentalContractRepository.existsCurrentByRentalRequest_Id(REQUEST_ID)).thenReturn(false);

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
        when(rentalContractRepository.existsCurrentByRentalRequest_Id(REQUEST_ID)).thenReturn(false);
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
        when(rentalContractRepository.existsCurrentByRentalRequest_Id(REQUEST_ID)).thenReturn(false);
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
        when(rentalContractRepository.existsCurrentByRentalRequest_Id(REQUEST_ID)).thenReturn(false);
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
        when(rentalContractRepository.existsCurrentByRentalRequest_Id(REQUEST_ID)).thenReturn(false);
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
        existing.setStatus(RentalContractStatus.DRAFT);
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
        List<String> savedStatuses = new java.util.ArrayList<>();
        when(rentalContractRepository.saveAndFlush(anyContract())).thenAnswer(invocation -> {
            RentalContract contract = invocation.getArgument(0);
            contract.setId(1L);
            savedStatuses.add(contract.getStatus());
            return contract;
        });
        when(rentalContractMapper.toResponse(anyContract())).thenReturn(expected);

        RentalContractResponse result = rentalContractService.getOrCreateByRentalRequest(
                OWNER_ID, "OWNER", REQUEST_ID);

        assertSame(expected, result);
        verify(rentalContractRepository, org.mockito.Mockito.times(2)).saveAndFlush(anyContract());
        // Lưu DRAFT trước rồi kích hoạt ACTIVE ngay theo nghiệp vụ.
        assertEquals(List.of(RentalContractStatus.DRAFT, RentalContractStatus.ACTIVE), savedStatuses);
    }

    @Test
    void getOrCreate_letsRenterViewOwnContract() {
        RentalContract existing = new RentalContract();
        existing.setId(1L);
        existing.setStatus(RentalContractStatus.ACTIVE);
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
    void getOrCreate_recreatesDraftWhenExistingContractIsEnded() {
        RentalContractResponse expected = expectedResponse();
        RentalContract ended = new RentalContract();
        ended.setId(7L);
        ended.setStatus(RentalContractStatus.CANCELLED);

        when(rentalRequestRepository.findById(REQUEST_ID)).thenReturn(Optional.of(rentalRequest));
        when(rentalContractRepository.findByRentalRequest_Id(REQUEST_ID))
                .thenReturn(Optional.of(ended));
        List<String> savedStatuses = new java.util.ArrayList<>();
        when(rentalContractRepository.saveAndFlush(anyContract())).thenAnswer(invocation -> {
            RentalContract contract = invocation.getArgument(0);
            contract.setId(8L);
            savedStatuses.add(contract.getStatus());
            return contract;
        });
        when(rentalContractMapper.toResponse(anyContract())).thenReturn(expected);

        rentalContractService.getOrCreateByRentalRequest(OWNER_ID, "OWNER", REQUEST_ID);

        verify(rentalContractRepository, org.mockito.Mockito.times(2)).saveAndFlush(anyContract());
        // Lưu DRAFT trước, kích hoạt ACTIVE ngay sau đó — không có bước thủ công.
        assertEquals(List.of(RentalContractStatus.DRAFT, RentalContractStatus.ACTIVE), savedStatuses);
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
    @Test
    void updateContract_updatesDraftContractFields() {
        RentalContract contract = draftContract();
        UpdateContractRequest request = new UpdateContractRequest(
                LocalDateTime.now().plusDays(2),
                LocalDateTime.now().plusMonths(6),
                new BigDecimal("4000000"),
                new BigDecimal("8000000"),
                10,
                "Điều khoản đã chỉnh sửa.");

        when(rentalContractRepository.findById(1L)).thenReturn(Optional.of(contract));
        when(rentalContractRepository.saveAndFlush(anyContract())).thenAnswer(invocation -> invocation.getArgument(0));
        RentalContractResponse expected = expectedResponse();
        when(rentalContractMapper.toResponse(anyContract())).thenReturn(expected);

        RentalContractResponse result = rentalContractService.updateContract(OWNER_ID, 1L, request);

        assertSame(expected, result);
        assertEquals(request.monthlyPrice(), contract.getMonthlyPrice());
        assertEquals(request.deposit(), contract.getDeposit());
        assertEquals(request.paymentDueDay(), contract.getPaymentDueDay());
        assertEquals(request.endDate(), contract.getEndDate());
        assertEquals("Điều khoản đã chỉnh sửa.", contract.getTerms());
        assertNotNull(contract.getUpdatedAt());
    }

    @Test
    void updateContract_blankTermsReRendersTemplateWithUpdatedData() {
        RentalContract contract = draftContract();
        contract.setTerms("Điều khoản cũ.");
        UpdateContractRequest request = new UpdateContractRequest(
                null, null, new BigDecimal("5000000"), null, null, "   ");

        when(rentalContractRepository.findById(1L)).thenReturn(Optional.of(contract));
        when(rentalContractRepository.saveAndFlush(anyContract())).thenAnswer(invocation -> invocation.getArgument(0));
        when(rentalContractMapper.toResponse(anyContract())).thenReturn(expectedResponse());

        rentalContractService.updateContract(OWNER_ID, 1L, request);

        assertEquals(new BigDecimal("5000000"), contract.getMonthlyPrice());
        assertEquals(true, contract.getTerms().contains("Căn cứ vào nhu cầu và khả năng của hai bên"));
        assertEquals(true, contract.getTerms().contains("5.000.000"));
    }

    @Test
    void updateContract_keepsFieldsWhenRequestValuesAreNull() {
        RentalContract contract = draftContract();
        LocalDateTime originalStart = contract.getStartDate();
        String originalTerms = contract.getTerms();
        UpdateContractRequest request = new UpdateContractRequest(
                null, null, null, null, null, null);

        when(rentalContractRepository.findById(1L)).thenReturn(Optional.of(contract));
        when(rentalContractRepository.saveAndFlush(anyContract())).thenAnswer(invocation -> invocation.getArgument(0));
        when(rentalContractMapper.toResponse(anyContract())).thenReturn(expectedResponse());

        rentalContractService.updateContract(OWNER_ID, 1L, request);

        assertEquals(originalStart, contract.getStartDate());
        assertEquals(originalTerms, contract.getTerms());
    }

    @Test
    void updateContract_rejectsUnknownContract() {
        when(rentalContractRepository.findById(99L)).thenReturn(Optional.empty());

        AppException exception = assertThrows(AppException.class,
                () -> rentalContractService.updateContract(OWNER_ID, 99L,
                        new UpdateContractRequest(null, null, null, null, null, null)));

        assertEquals(ErrorCode.RENTAL_CONTRACT_NOT_FOUND, exception.getErrorCode());
        assertEquals(HttpStatus.NOT_FOUND, exception.getHttpStatus());
        verify(rentalContractRepository, never()).saveAndFlush(anyContract());
    }

    @Test
    void updateContract_rejectsOwnerOtherThanContractOwner() {
        RentalContract contract = draftContract();

        when(rentalContractRepository.findById(1L)).thenReturn(Optional.of(contract));

        AppException exception = assertThrows(AppException.class,
                () -> rentalContractService.updateContract(OWNER_ID + 5, 1L,
                        new UpdateContractRequest(null, null, null, null, null, null)));

        assertEquals(ErrorCode.AUTH_FORBIDDEN, exception.getErrorCode());
        assertEquals(HttpStatus.FORBIDDEN, exception.getHttpStatus());
        verify(rentalContractRepository, never()).saveAndFlush(anyContract());
    }

    @Test
    void updateContract_rejectsNonDraftContract() {
        RentalContract contract = draftContract();
        contract.setStatus(RentalContractStatus.ACTIVE);

        when(rentalContractRepository.findById(1L)).thenReturn(Optional.of(contract));

        AppException exception = assertThrows(AppException.class,
                () -> rentalContractService.updateContract(OWNER_ID, 1L,
                        new UpdateContractRequest(null, null, null, null, null, null)));

        assertEquals(ErrorCode.RENTAL_CONTRACT_UPDATE_CONFLICT, exception.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, exception.getHttpStatus());
        verify(rentalContractRepository, never()).saveAndFlush(anyContract());
    }

    @Test
    void updateContract_rejectsEndDateBeforeStartDate() {
        RentalContract contract = draftContract();
        UpdateContractRequest request = new UpdateContractRequest(
                LocalDateTime.now().plusDays(5),
                LocalDateTime.now().plusDays(1),
                null, null, null, null);

        when(rentalContractRepository.findById(1L)).thenReturn(Optional.of(contract));

        AppException exception = assertThrows(AppException.class,
                () -> rentalContractService.updateContract(OWNER_ID, 1L, request));

        assertEquals(ErrorCode.VALIDATION_FAILED, exception.getErrorCode());
        assertEquals(HttpStatus.BAD_REQUEST, exception.getHttpStatus());
        verify(rentalContractRepository, never()).saveAndFlush(anyContract());
    }

    private RentalContract draftContract() {
        RentalContract contract = new RentalContract();
        contract.setId(1L);
        contract.setRentalRequest(rentalRequest);
        contract.setRoom(room);
        contract.setOwner(room.getHostel().getOwner());
        contract.setRenter(rentalRequest.getRenter());
        contract.setStartDate(LocalDateTime.now().plusDays(1));
        contract.setEndDate(LocalDateTime.now().plusMonths(12));
        contract.setMonthlyPrice(new BigDecimal("3500000"));
        contract.setDeposit(new BigDecimal("7000000"));
        contract.setPaymentDueDay(5);
        contract.setTerms("Điều khoản ban đầu.");
        contract.setStatus(RentalContractStatus.DRAFT);
        return contract;
    }

    @Test
    void updateContractStatus_cancelsDraftContract() {
        RentalContract contract = draftContract();
        UpdateContractStatusRequest request =
                new UpdateContractStatusRequest(RentalContractStatus.CANCELLED);

        when(rentalContractRepository.findById(1L)).thenReturn(Optional.of(contract));
        when(rentalContractRepository.saveAndFlush(anyContract()))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(rentalContractMapper.toResponse(anyContract())).thenReturn(expectedResponse());

        rentalContractService.updateContractStatus(OWNER_ID, 1L, request);

        assertEquals(RentalContractStatus.CANCELLED, contract.getStatus());
        assertNotNull(contract.getUpdatedAt());
        // Huỷ hợp đồng nháp phải trả phòng và đăng lại tin (trigger DB chỉ xử lý ACTIVE).
        verify(roomService).releaseRoomAfterContractCancelled(9L);
    }

    @Test
    void updateContractStatus_cancelsPendingSignatureAndReleasesRoom() {
        RentalContract contract = draftContract();
        contract.setStatus(RentalContractStatus.PENDING_SIGNATURE);
        UpdateContractStatusRequest request =
                new UpdateContractStatusRequest(RentalContractStatus.CANCELLED);

        when(rentalContractRepository.findById(1L)).thenReturn(Optional.of(contract));
        when(rentalContractRepository.saveAndFlush(anyContract()))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(rentalContractMapper.toResponse(anyContract())).thenReturn(expectedResponse());

        rentalContractService.updateContractStatus(OWNER_ID, 1L, request);

        assertEquals(RentalContractStatus.CANCELLED, contract.getStatus());
        verify(roomService).releaseRoomAfterContractCancelled(9L);
    }

    @Test
    void updateContractStatus_activatesContractWithAcceptedRentRequestAndAvailableRoom() {
        RentalContract contract = draftContract();
        contract.getRentalRequest().setRequestType(RentalRequestType.RENT);
        contract.getRentalRequest().setStatus(RentalRequestStatus.ACCEPTED);
        UpdateContractStatusRequest request =
                new UpdateContractStatusRequest(RentalContractStatus.ACTIVE);

        when(rentalContractRepository.findById(1L)).thenReturn(Optional.of(contract));
        when(rentalContractRepository.findByRoom_IdAndStatus(9L, RentalContractStatus.ACTIVE))
                .thenReturn(Optional.empty());
        when(rentalContractRepository.saveAndFlush(anyContract()))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(rentalContractMapper.toResponse(anyContract())).thenReturn(expectedResponse());

        rentalContractService.updateContractStatus(OWNER_ID, 1L, request);

        assertEquals(RentalContractStatus.ACTIVE, contract.getStatus());
        // Đồng bộ phòng/bài đăng do trigger DB đảm nhiệm, Java không can thiệp.
        assertEquals("AVAILABLE", contract.getRoom().getStatus());
    }

    @Test
    void updateContractStatus_activatesContractEvenWhenRoomRentedByItsOwnDraft() {
        RentalContract contract = draftContract();
        contract.getRentalRequest().setRequestType(RentalRequestType.RENT);
        contract.getRentalRequest().setStatus(RentalRequestStatus.ACCEPTED);
        // Luồng chuẩn: phòng RENTED do chính hợp đồng nháp này giữ từ khi chấp nhận yêu cầu.
        contract.getRoom().setStatus("RENTED");
        UpdateContractStatusRequest request =
                new UpdateContractStatusRequest(RentalContractStatus.ACTIVE);

        when(rentalContractRepository.findById(1L)).thenReturn(Optional.of(contract));
        when(rentalContractRepository.findByRoom_IdAndStatus(9L, RentalContractStatus.ACTIVE))
                .thenReturn(Optional.empty());
        when(rentalContractRepository.saveAndFlush(anyContract()))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(rentalContractMapper.toResponse(anyContract())).thenReturn(expectedResponse());

        rentalContractService.updateContractStatus(OWNER_ID, 1L, request);

        assertEquals(RentalContractStatus.ACTIVE, contract.getStatus());
        // Đồng bộ phòng/bài đăng do trigger DB đảm nhiệm, Java không can thiệp.
        assertEquals("RENTED", contract.getRoom().getStatus());
    }

    @Test
    void updateContractStatus_rejectsActivationWhenRoomHasActiveContract() {
        RentalContract contract = draftContract();
        contract.getRentalRequest().setRequestType(RentalRequestType.RENT);
        UpdateContractStatusRequest request =
                new UpdateContractStatusRequest(RentalContractStatus.ACTIVE);

        when(rentalContractRepository.findById(1L)).thenReturn(Optional.of(contract));
        when(rentalContractRepository.findByRoom_IdAndStatus(9L, RentalContractStatus.ACTIVE))
                .thenReturn(Optional.of(new RentalContract()));

        AppException exception = assertThrows(AppException.class,
                () -> rentalContractService.updateContractStatus(OWNER_ID, 1L, request));

        assertEquals(ErrorCode.RENTAL_CONTRACT_STATUS_UPDATE_CONFLICT, exception.getErrorCode());
        verify(rentalContractRepository, never()).saveAndFlush(anyContract());
    }

    @Test
    void updateContractStatus_activatesContractFromConfirmedViewingRequest() {
        RentalContract contract = draftContract();
        // Luồng xác nhận thuê sau khi xem phòng: hợp đồng từ yêu cầu VIEWING đã ACCEPTED.
        contract.getRentalRequest().setRequestType(RentalRequestType.VIEWING);
        contract.getRentalRequest().setStatus(RentalRequestStatus.ACCEPTED);
        UpdateContractStatusRequest request =
                new UpdateContractStatusRequest(RentalContractStatus.ACTIVE);

        when(rentalContractRepository.findById(1L)).thenReturn(Optional.of(contract));
        when(rentalContractRepository.findByRoom_IdAndStatus(9L, RentalContractStatus.ACTIVE))
                .thenReturn(Optional.empty());
        when(rentalContractRepository.saveAndFlush(anyContract()))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(rentalContractMapper.toResponse(anyContract())).thenReturn(expectedResponse());

        rentalContractService.updateContractStatus(OWNER_ID, 1L, request);

        assertEquals(RentalContractStatus.ACTIVE, contract.getStatus());
    }

    @Test
    void updateContractStatus_rejectsActivationForUnacceptedRequest() {
        RentalContract contract = draftContract();
        contract.getRentalRequest().setRequestType(RentalRequestType.RENT);
        contract.getRentalRequest().setStatus(RentalRequestStatus.REJECTED);
        UpdateContractStatusRequest request =
                new UpdateContractStatusRequest(RentalContractStatus.ACTIVE);

        when(rentalContractRepository.findById(1L)).thenReturn(Optional.of(contract));

        AppException exception = assertThrows(AppException.class,
                () -> rentalContractService.updateContractStatus(OWNER_ID, 1L, request));

        assertEquals(ErrorCode.RENTAL_CONTRACT_STATUS_UPDATE_CONFLICT, exception.getErrorCode());
        verify(rentalContractRepository, never()).saveAndFlush(anyContract());
    }

    @Test
    void updateContractStatus_completesActiveContractWithEndDate() {
        RentalContract contract = draftContract();
        contract.setStatus(RentalContractStatus.ACTIVE);
        UpdateContractStatusRequest request =
                new UpdateContractStatusRequest(RentalContractStatus.COMPLETED);

        when(rentalContractRepository.findById(1L)).thenReturn(Optional.of(contract));
        when(rentalContractRepository.saveAndFlush(anyContract()))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(rentalContractMapper.toResponse(anyContract())).thenReturn(expectedResponse());

        rentalContractService.updateContractStatus(OWNER_ID, 1L, request);

        assertEquals(RentalContractStatus.COMPLETED, contract.getStatus());
        // ACTIVE -> COMPLETED do trigger DB đồng bộ phòng/bài đăng, Java không gọi lại.
        verify(roomService, never()).releaseRoomAfterContractCancelled(any());
    }

    @Test
    void updateContractStatus_rejectsCompletedWithoutEndDate() {
        RentalContract contract = draftContract();
        contract.setStatus(RentalContractStatus.ACTIVE);
        contract.setEndDate(null);
        UpdateContractStatusRequest request =
                new UpdateContractStatusRequest(RentalContractStatus.COMPLETED);

        when(rentalContractRepository.findById(1L)).thenReturn(Optional.of(contract));

        AppException exception = assertThrows(AppException.class,
                () -> rentalContractService.updateContractStatus(OWNER_ID, 1L, request));

        assertEquals(ErrorCode.RENTAL_CONTRACT_STATUS_UPDATE_CONFLICT, exception.getErrorCode());
        verify(rentalContractRepository, never()).saveAndFlush(anyContract());
    }

    @Test
    void updateContractStatus_terminatesActiveContract() {
        RentalContract contract = draftContract();
        contract.setStatus(RentalContractStatus.ACTIVE);
        UpdateContractStatusRequest request =
                new UpdateContractStatusRequest(RentalContractStatus.TERMINATED);

        when(rentalContractRepository.findById(1L)).thenReturn(Optional.of(contract));
        when(rentalContractRepository.saveAndFlush(anyContract()))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(rentalContractMapper.toResponse(anyContract())).thenReturn(expectedResponse());

        rentalContractService.updateContractStatus(OWNER_ID, 1L, request);

        assertEquals(RentalContractStatus.TERMINATED, contract.getStatus());
        verify(roomService, never()).releaseRoomAfterContractCancelled(any());
    }

    @Test
    void updateContractStatus_rejectsInvalidTransition() {
        RentalContract contract = draftContract();
        contract.setStatus(RentalContractStatus.CANCELLED);
        UpdateContractStatusRequest request =
                new UpdateContractStatusRequest(RentalContractStatus.ACTIVE);

        when(rentalContractRepository.findById(1L)).thenReturn(Optional.of(contract));

        AppException exception = assertThrows(AppException.class,
                () -> rentalContractService.updateContractStatus(OWNER_ID, 1L, request));

        assertEquals(ErrorCode.RENTAL_CONTRACT_STATUS_UPDATE_CONFLICT, exception.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, exception.getHttpStatus());
        verify(rentalContractRepository, never()).saveAndFlush(anyContract());
    }

    @Test
    void updateContractStatus_mapsSignatureConstraintViolationToConflict() {
        RentalContract contract = draftContract();
        contract.getRentalRequest().setRequestType(RentalRequestType.RENT);
        UpdateContractStatusRequest request =
                new UpdateContractStatusRequest(RentalContractStatus.ACTIVE);

        when(rentalContractRepository.findById(1L)).thenReturn(Optional.of(contract));
        when(rentalContractRepository.findByRoom_IdAndStatus(9L, RentalContractStatus.ACTIVE))
                .thenReturn(Optional.empty());
        when(rentalContractRepository.saveAndFlush(anyContract()))
                .thenThrow(new DataIntegrityViolationException(
                        "An active contract requires an accepted request"));

        AppException exception = assertThrows(AppException.class,
                () -> rentalContractService.updateContractStatus(OWNER_ID, 1L, request));

        assertEquals(ErrorCode.RENTAL_CONTRACT_STATUS_UPDATE_CONFLICT, exception.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, exception.getHttpStatus());
    }

    @Test
    void updateContractStatus_rejectsUnknownContract() {
        when(rentalContractRepository.findById(99L)).thenReturn(Optional.empty());

        AppException exception = assertThrows(AppException.class,
                () -> rentalContractService.updateContractStatus(OWNER_ID, 99L,
                        new UpdateContractStatusRequest(RentalContractStatus.CANCELLED)));

        assertEquals(ErrorCode.RENTAL_CONTRACT_NOT_FOUND, exception.getErrorCode());
        assertEquals(HttpStatus.NOT_FOUND, exception.getHttpStatus());
    }

    @Test
    void updateContractStatus_rejectsOwnerOtherThanContractOwner() {
        RentalContract contract = draftContract();

        when(rentalContractRepository.findById(1L)).thenReturn(Optional.of(contract));

        AppException exception = assertThrows(AppException.class,
                () -> rentalContractService.updateContractStatus(OWNER_ID + 5, 1L,
                        new UpdateContractStatusRequest(RentalContractStatus.CANCELLED)));

        assertEquals(ErrorCode.AUTH_FORBIDDEN, exception.getErrorCode());
        assertEquals(HttpStatus.FORBIDDEN, exception.getHttpStatus());
        verify(rentalContractRepository, never()).saveAndFlush(anyContract());
    }

    private RentalContract endedContract(String status) {
        RentalContract contract = new RentalContract();
        contract.setId(21L);
        contract.setRentalRequest(rentalRequest);
        contract.setRoom(room);
        contract.setOwner(room.getHostel().getOwner());
        contract.setRenter(rentalRequest.getRenter());
        contract.setStartDate(LocalDateTime.now().minusMonths(6));
        contract.setEndDate(LocalDateTime.now().minusDays(1));
        contract.setMonthlyPrice(new BigDecimal("3500000"));
        contract.setDeposit(new BigDecimal("7000000"));
        contract.setPaymentDueDay(5);
        contract.setTerms("Điều khoản hợp đồng cũ.");
        contract.setStatus(status);
        return contract;
    }

    @Test
    void getRentalHistory_ownerScopesToOwnEndedContracts() {
        Page<RentalContract> contractPage = new org.springframework.data.domain.PageImpl<>(
                List.of(endedContract(RentalContractStatus.COMPLETED)));
        RentalContractResponse expected = expectedResponse();

        when(rentalContractRepository.findEndedContracts(
                eq(OWNER_ID), isNull(), anyCollection(), isNull(), isNull(),
                isNull(), isNull(), any(Pageable.class)))
                .thenReturn(contractPage);
        when(rentalContractMapper.toResponse(anyContract())).thenReturn(expected);

        rentalhub_be.common.response.PageResponse<RentalContractResponse> result =
                rentalContractService.getRentalHistory(
                        OWNER_ID, "OWNER", null, null, null, null, null,
                        PageRequest.of(0, 9));

        assertEquals(1, result.content().size());
        assertSame(expected, result.content().get(0));
        assertEquals(1, result.totalElements());
    }

    @Test
    void getRentalHistory_renterScopesToOwnHistory() {
        Page<RentalContract> contractPage = new org.springframework.data.domain.PageImpl<>(
                List.of(endedContract(RentalContractStatus.TERMINATED)));
        RentalContractResponse expected = expectedResponse();

        when(rentalContractRepository.findEndedContracts(
                isNull(), eq(RENTER_ID), anyCollection(), isNull(), isNull(),
                isNull(), isNull(), any(Pageable.class)))
                .thenReturn(contractPage);
        when(rentalContractMapper.toResponse(anyContract())).thenReturn(expected);

        rentalhub_be.common.response.PageResponse<RentalContractResponse> result =
                rentalContractService.getRentalHistory(
                        RENTER_ID, "RENTER", null, null, null, null, null,
                        PageRequest.of(0, 9));

        assertEquals(1, result.content().size());
    }

    @Test
    void getRentalHistory_passesKeywordDateAndRoomFilters() {
        Page<RentalContract> contractPage =
                new org.springframework.data.domain.PageImpl<>(List.of());
        LocalDate from = LocalDate.of(2026, 1, 1);
        LocalDate to = LocalDate.of(2026, 6, 30);
        List<String> statuses = List.of(RentalContractStatus.COMPLETED, "ACTIVE");

        when(rentalContractRepository.findEndedContracts(
                eq(OWNER_ID), isNull(),
                eq(List.of(RentalContractStatus.COMPLETED)),
                eq("an"), eq(from.atStartOfDay()), eq(to.plusDays(1).atStartOfDay()),
                eq(9L), any(Pageable.class)))
                .thenReturn(contractPage);

        rentalContractService.getRentalHistory(
                OWNER_ID, "OWNER", "  An  ", statuses, from, to, 9L,
                PageRequest.of(0, 9));

        verify(rentalContractRepository).findEndedContracts(
                eq(OWNER_ID), isNull(),
                eq(List.of(RentalContractStatus.COMPLETED)),
                eq("an"), eq(from.atStartOfDay()), eq(to.plusDays(1).atStartOfDay()),
                eq(9L), any(Pageable.class));
    }

    @Test
    void getRentalHistory_rejectsStatusOutsideEndedSet() {
        AppException exception = assertThrows(AppException.class,
                () -> rentalContractService.getRentalHistory(
                        OWNER_ID, "OWNER", null, List.of(RentalContractStatus.ACTIVE),
                        null, null, null, PageRequest.of(0, 9)));

        assertEquals(ErrorCode.VALIDATION_FAILED, exception.getErrorCode());
        assertEquals(HttpStatus.BAD_REQUEST, exception.getHttpStatus());
        verify(rentalContractRepository, never())
                .findEndedContracts(any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void getRentalHistory_rejectsUnknownRole() {
        AppException exception = assertThrows(AppException.class,
                () -> rentalContractService.getRentalHistory(
                        1L, "ADMIN", null, null, null, null, null, PageRequest.of(0, 9)));

        assertEquals(ErrorCode.AUTH_FORBIDDEN, exception.getErrorCode());
        assertEquals(HttpStatus.FORBIDDEN, exception.getHttpStatus());
        verify(rentalContractRepository, never())
                .findEndedContracts(any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void getMyContractsForRenter_returnsAllContractsNewestFirst() {
        RentalContract active = endedContract(RentalContractStatus.ACTIVE);
        RentalContract terminated = endedContract(RentalContractStatus.TERMINATED);
        RentalContractResponse activeResponse = expectedResponse();
        RentalContractResponse terminatedResponse = expectedResponse();

        when(rentalContractRepository.findByRenter_IdOrderByCreatedAtDescIdDesc(RENTER_ID))
                .thenReturn(List.of(active, terminated));
        when(rentalContractMapper.toResponse(active)).thenReturn(activeResponse);
        when(rentalContractMapper.toResponse(terminated)).thenReturn(terminatedResponse);

        List<RentalContractResponse> result =
                rentalContractService.getMyContractsForRenter(RENTER_ID);

        assertEquals(2, result.size());
        assertSame(activeResponse, result.get(0));
        assertSame(terminatedResponse, result.get(1));
        verify(rentalContractRepository)
                .findByRenter_IdOrderByCreatedAtDescIdDesc(RENTER_ID);
    }
}
