package rentalhub_be.services.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import rentalhub_be.common.constant.RentalContractStatus;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.config.AuthPrincipal;
import rentalhub_be.dto.reviews.ContractReviewEligibilityResponse;
import rentalhub_be.dto.reviews.CreateReviewRequest;
import rentalhub_be.dto.reviews.OwnerReviewSummaryResponse;
import rentalhub_be.dto.reviews.UpdateReviewRequest;
import rentalhub_be.entities.Hostel;
import rentalhub_be.entities.RentalContract;
import rentalhub_be.entities.Review;
import rentalhub_be.entities.Room;
import rentalhub_be.entities.User;
import rentalhub_be.mapper.ReviewMapper;
import rentalhub_be.repository.RentalContractRepository;
import rentalhub_be.repository.ReviewRepository;
import rentalhub_be.repository.ReviewRepository.OwnerReviewSummary;

class ReviewServiceImplTest {

    private static final Long RENTER_ID = 3L;
    private static final Long OTHER_RENTER_ID = 4L;
    private static final Long OWNER_ID = 7L;
    private static final Long ROOM_ID = 9L;
    private static final Long CONTRACT_ID = 21L;
    private static final Long REVIEW_ID = 33L;

    private ReviewRepository reviewRepository;
    private RentalContractRepository rentalContractRepository;
    private ReviewServiceImpl reviewService;
    private ReviewMapper reviewMapper;

    private RentalContract contract;
    private Room room;
    private Hostel hostel;
    private User owner;
    private User renter;
    private AuthPrincipal renterPrincipal;

    @BeforeEach
    void setUp() {
        reviewRepository = mock(ReviewRepository.class);
        rentalContractRepository = mock(RentalContractRepository.class);
        reviewMapper = new ReviewMapper();
        reviewService = new ReviewServiceImpl(reviewRepository, rentalContractRepository, reviewMapper,
                mock(rentalhub_be.services.RoomReviewSummaryService.class));

        owner = mock(User.class);
        when(owner.getId()).thenReturn(OWNER_ID);
        when(owner.getFullName()).thenReturn("Chủ trọ Test");

        renter = mock(User.class);
        when(renter.getId()).thenReturn(RENTER_ID);
        when(renter.getFullName()).thenReturn("Người thuê Test");
        when(renter.getAvatarUrl()).thenReturn(null);

        hostel = mock(Hostel.class);
        when(hostel.getName()).thenReturn("Nhà trọ Test");
        when(hostel.getOwner()).thenReturn(owner);

        room = mock(Room.class);
        when(room.getId()).thenReturn(ROOM_ID);
        when(room.getName()).thenReturn("Phòng 101");
        when(room.getHostel()).thenReturn(hostel);

        contract = mock(RentalContract.class);
        when(contract.getId()).thenReturn(CONTRACT_ID);
        when(contract.getRoom()).thenReturn(room);
        when(contract.getOwner()).thenReturn(owner);
        when(contract.getRenter()).thenReturn(renter);

        renterPrincipal = new AuthPrincipal(101L, RENTER_ID, "renter1",
                "renter@test.com", "Người thuê Test", "RENTER");
    }

    private void givenContract(String status,
            LocalDateTime startDate, LocalDateTime endDate, LocalDateTime endedAt) {
        when(contract.getStatus()).thenReturn(status);
        when(contract.getStartDate()).thenReturn(startDate);
        when(contract.getEndDate()).thenReturn(endDate);
        when(contract.getEndedAt()).thenReturn(endedAt);
        when(rentalContractRepository.findById(CONTRACT_ID)).thenReturn(Optional.of(contract));
    }

    private CreateReviewRequest createRequest() {
        return new CreateReviewRequest(CONTRACT_ID, 5, "Phòng sạch, chủ trọ nhiệt tình.", 5);
    }

    /* ---------- 1. Tạo đánh giá thành công ---------- */

    @Test
    void create_review_success_whenRenterLivedThreeMonthsOrMore() {
        LocalDateTime now = LocalDateTime.now();
        // Hợp đồng 6 tháng, đã ở 4 tháng và đã COMPLETED (trả phòng).
        givenContract(RentalContractStatus.COMPLETED,
                now.minusMonths(4), now.plusMonths(2), now.minusDays(3));
        when(reviewRepository.existsByRentalContract_Id(CONTRACT_ID)).thenReturn(false);
        when(reviewRepository.saveAndFlush(any(Review.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var response = reviewService.create(renterPrincipal, createRequest());

        assertNotNull(response);
        assertEquals(CONTRACT_ID, response.rentalContractId());
        assertEquals(RENTER_ID, response.tenantId());
        assertEquals(OWNER_ID, response.ownerId());
        assertEquals(ROOM_ID, response.roomId());
        assertEquals("Phòng 101", response.roomName());
        assertEquals(5, response.rating());
        assertEquals(5, response.ownerRating());
        assertEquals("VISIBLE", response.status());

        ArgumentCaptor<Review> captor = ArgumentCaptor.forClass(Review.class);
        verify(reviewRepository).saveAndFlush(captor.capture());
        // OwnerId luôn suy ra từ hợp đồng — client không gửi và không thể thao túng.
        assertEquals(OWNER_ID, captor.getValue().getOwner().getId());
        assertEquals(RENTER_ID, captor.getValue().getTenant().getId());
    }

    /* ---------- 2. Hợp đồng 6 tháng nhưng mới ở thực tế 1 tháng ---------- */

    @Test
    void create_review_rejected_whenActualTenancyShorterThanThreeMonths() {
        LocalDateTime now = LocalDateTime.now();
        // Hợp đồng 6 tháng nhưng mới ở thực tế 1 tháng (COMPLETED sau khi trả phòng sớm).
        givenContract(RentalContractStatus.COMPLETED,
                now.minusMonths(1), now.plusMonths(5), now.minusDays(2));
        when(reviewRepository.existsByRentalContract_Id(CONTRACT_ID)).thenReturn(false);

        AppException exception = assertThrows(AppException.class,
                () -> reviewService.create(renterPrincipal, createRequest()));

        assertEquals(ErrorCode.REVIEW_TENANCY_TOO_SHORT, exception.getErrorCode());
        assertEquals(HttpStatus.BAD_REQUEST, exception.getHttpStatus());
        verify(reviewRepository, never()).saveAndFlush(any(Review.class));
    }

    /* ---------- 3. Hợp đồng chưa đủ 3 tháng ---------- */

    @Test
    void create_review_rejected_whenContractDurationShorterThanThreeMonths() {
        LocalDateTime now = LocalDateTime.now();
        // Hợp đồng 2 tháng, đã ở đủ 2 tháng rồi kết thúc.
        givenContract(RentalContractStatus.COMPLETED,
                now.minusMonths(2), now.minusDays(5), now.minusDays(5));
        when(reviewRepository.existsByRentalContract_Id(CONTRACT_ID)).thenReturn(false);

        AppException exception = assertThrows(AppException.class,
                () -> reviewService.create(renterPrincipal, createRequest()));

        assertEquals(ErrorCode.REVIEW_TENANCY_TOO_SHORT, exception.getErrorCode());
        assertEquals(HttpStatus.BAD_REQUEST, exception.getHttpStatus());
    }

    /* ---------- 4. Hợp đồng không tồn tại ---------- */

    @Test
    void create_review_rejected_whenContractNotFound() {
        when(rentalContractRepository.findById(CONTRACT_ID)).thenReturn(Optional.empty());

        AppException exception = assertThrows(AppException.class,
                () -> reviewService.create(renterPrincipal, createRequest()));

        assertEquals(ErrorCode.REVIEW_CONTRACT_NOT_FOUND, exception.getErrorCode());
        assertEquals(HttpStatus.NOT_FOUND, exception.getHttpStatus());
    }

    /* ---------- 5. Đánh giá hợp đồng của người khác ---------- */

    @Test
    void create_review_rejected_whenContractBelongsToAnotherRenter() {
        LocalDateTime now = LocalDateTime.now();
        givenContract(RentalContractStatus.ACTIVE,
                now.minusMonths(6), now.plusMonths(6), null);

        AuthPrincipal otherPrincipal = new AuthPrincipal(102L, OTHER_RENTER_ID, "other1",
                "other@test.com", "Người khác", "RENTER");

        AppException exception = assertThrows(AppException.class,
                () -> reviewService.create(otherPrincipal, createRequest()));

        assertEquals(ErrorCode.REVIEW_FORBIDDEN, exception.getErrorCode());
        assertEquals(HttpStatus.FORBIDDEN, exception.getHttpStatus());
        verify(reviewRepository, never()).saveAndFlush(any(Review.class));
    }

    /* ---------- 6. Đã đánh giá hợp đồng trước đó ---------- */

    @Test
    void create_review_rejected_whenAlreadyReviewed() {
        LocalDateTime now = LocalDateTime.now();
        givenContract(RentalContractStatus.COMPLETED,
                now.minusMonths(4), now.plusMonths(2), now.minusDays(3));
        when(reviewRepository.existsByRentalContract_Id(CONTRACT_ID)).thenReturn(true);

        AppException exception = assertThrows(AppException.class,
                () -> reviewService.create(renterPrincipal, createRequest()));

        assertEquals(ErrorCode.REVIEW_ALREADY_EXISTS, exception.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, exception.getHttpStatus());
    }

    /* ---------- 7. Hai request đồng thời: chỉ một thành công ---------- */

    @Test
    void create_review_rejected_whenConcurrentDuplicateHitsUniqueConstraint() {
        LocalDateTime now = LocalDateTime.now();
        givenContract(RentalContractStatus.COMPLETED,
                now.minusMonths(4), now.plusMonths(2), now.minusDays(3));
        // Request thứ hai vượt qua bước exists (race condition) nhưng bị
        // unique constraint UQ_Reviews_RentalContractId chặn ở database.
        when(reviewRepository.existsByRentalContract_Id(CONTRACT_ID)).thenReturn(false);
        when(reviewRepository.saveAndFlush(any(Review.class)))
                .thenThrow(new DataIntegrityViolationException("UQ_Reviews_RentalContractId"));

        AppException exception = assertThrows(AppException.class,
                () -> reviewService.create(renterPrincipal, createRequest()));

        assertEquals(ErrorCode.REVIEW_ALREADY_EXISTS, exception.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, exception.getHttpStatus());
    }

    /* ---------- 8. Hợp đồng huỷ / nháp: chưa có kỳ thuê thực tế ---------- */

    @Test
    void create_review_rejected_whenContractCancelled() {
        LocalDateTime now = LocalDateTime.now();
        givenContract(RentalContractStatus.CANCELLED,
                now, now.plusMonths(6), null);

        AppException exception = assertThrows(AppException.class,
                () -> reviewService.create(renterPrincipal, createRequest()));

        assertEquals(ErrorCode.REVIEW_NOT_ELIGIBLE, exception.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, exception.getHttpStatus());
    }

    @Test
    void create_review_rejected_whenContractIsDraft() {
        LocalDateTime now = LocalDateTime.now();
        givenContract(RentalContractStatus.DRAFT,
                now, now.plusMonths(6), null);

        AppException exception = assertThrows(AppException.class,
                () -> reviewService.create(renterPrincipal, createRequest()));

        assertEquals(ErrorCode.REVIEW_NOT_ELIGIBLE, exception.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, exception.getHttpStatus());
    }

    /* ---------- Chỉnh sửa đánh giá ---------- */

    private Review givenOwnReview() {
        Review review = new Review();
        review.setId(REVIEW_ID);
        review.setRentalContract(contract);
        review.setTenant(renter);
        review.setOwner(owner);
        review.setRoomId(ROOM_ID);
        review.setRoomName("Phòng 101");
        review.setRating(4);
        review.setOwnerRating(4);
        review.setComment("Ban đầu ổn.");
        review.setStatus("VISIBLE");
        when(reviewRepository.findById(REVIEW_ID)).thenReturn(Optional.of(review));
        when(reviewRepository.save(review)).thenReturn(review);
        return review;
    }

    @Test
    void update_review_success_whenOwnReview() {
        Review review = givenOwnReview();

        var response = reviewService.update(renterPrincipal, REVIEW_ID,
                new UpdateReviewRequest(5, "Sửa lại đánh giá.", 5));

        assertEquals(5, review.getRating());
        assertEquals("Sửa lại đánh giá.", review.getComment());
        assertNotNull(review.getUpdatedAt());
        assertEquals(5, response.rating());
    }

    @Test
    void update_review_rejected_whenEditingAnotherTenantsReview() {
        givenOwnReview();

        AuthPrincipal otherPrincipal = new AuthPrincipal(102L, OTHER_RENTER_ID, "other1",
                "other@test.com", "Người khác", "RENTER");

        AppException exception = assertThrows(AppException.class,
                () -> reviewService.update(otherPrincipal, REVIEW_ID,
                        new UpdateReviewRequest(1, "Spam.", 2)));

        assertEquals(ErrorCode.REVIEW_FORBIDDEN, exception.getErrorCode());
        assertEquals(HttpStatus.FORBIDDEN, exception.getHttpStatus());
    }

    @Test
    void update_review_rejected_whenNoContentProvided() {
        givenOwnReview();

        AppException exception = assertThrows(AppException.class,
                () -> reviewService.update(renterPrincipal, REVIEW_ID,
                        new UpdateReviewRequest(null, null, null)));

        assertEquals(ErrorCode.REVIEW_VALIDATION_FAILED, exception.getErrorCode());
        assertEquals(HttpStatus.BAD_REQUEST, exception.getHttpStatus());
    }

    /* ---------- Kiểm tra quyền đánh giá ---------- */

    @Test
    void eligibility_returnsEligible_whenActiveThreeMonthsOrMore() {
        LocalDateTime now = LocalDateTime.now();
        givenContract(RentalContractStatus.COMPLETED,
                now.minusMonths(4), now.plusMonths(2), now.minusDays(3));
        when(reviewRepository.findByRentalContract_Id(CONTRACT_ID)).thenReturn(Optional.empty());

        var response = reviewService.getEligibility(renterPrincipal, CONTRACT_ID);

        assertTrue(response.eligible());
        assertTrue(response.reasons().isEmpty());
        assertEquals(3, response.monthsRented());
        assertEquals(3, response.minMonthsRequired());
        assertFalse(response.alreadyReviewed());
        assertNull(response.existingReviewId());
    }

    @Test
    void completedEarlyMoveOutContractIsReviewableAfterVerifiedStay() {
        LocalDateTime now = LocalDateTime.now();
        givenContract(RentalContractStatus.TERMINATED,
                now.minusMonths(5), now.plusMonths(7), now.minusDays(2));
        when(reviewRepository.findByRentalContract_Id(CONTRACT_ID)).thenReturn(Optional.empty());

        var response = reviewService.getEligibility(renterPrincipal, CONTRACT_ID);

        assertTrue(response.eligible());
        assertEquals(4, response.monthsRented());
    }

    @Test
    void eligibility_returnsReasons_whenIneligible() {
        LocalDateTime now = LocalDateTime.now();
        // Hợp đồng 2 tháng đã kết thúc: vừa thiếu thời hạn vừa thiếu thời gian thực tế.
        givenContract(RentalContractStatus.COMPLETED,
                now.minusMonths(2), now.minusDays(5), now.minusDays(5));
        when(reviewRepository.findByRentalContract_Id(CONTRACT_ID)).thenReturn(Optional.empty());

        var response = reviewService.getEligibility(renterPrincipal, CONTRACT_ID);

        assertFalse(response.eligible());
        assertTrue(response.reasons().contains("Thời hạn hợp đồng phải từ 3 tháng trở lên."));
        assertTrue(response.reasons().contains("Bạn cần thuê thực tế tối thiểu 3 tháng trước khi đánh giá."));
    }

    @Test
    void eligibility_marksAlreadyReviewed() {
        LocalDateTime now = LocalDateTime.now();
        givenContract(RentalContractStatus.COMPLETED,
                now.minusMonths(4), now.plusMonths(2), now.minusDays(3));
        Review existing = new Review();
        existing.setId(REVIEW_ID);
        when(reviewRepository.findByRentalContract_Id(CONTRACT_ID)).thenReturn(Optional.of(existing));

        var response = reviewService.getEligibility(renterPrincipal, CONTRACT_ID);

        assertFalse(response.eligible());
        assertTrue(response.alreadyReviewed());
        assertEquals(REVIEW_ID, response.existingReviewId());
        assertTrue(response.reasons().contains("Bạn đã đánh giá hợp đồng này."));
    }

    /* ---------- Danh sách hợp đồng đủ điều kiện ---------- */

    @Test
    void listEligible_returnsOnlyEligibleContracts() {
        LocalDateTime now = LocalDateTime.now();
        when(renter.getId()).thenReturn(RENTER_ID);

        RentalContract eligible = mock(RentalContract.class);
        when(eligible.getId()).thenReturn(31L);
        when(eligible.getRoom()).thenReturn(room);
        when(eligible.getOwner()).thenReturn(owner);
        when(eligible.getRenter()).thenReturn(renter);
        when(eligible.getStatus()).thenReturn(RentalContractStatus.COMPLETED);
        when(eligible.getStartDate()).thenReturn(now.minusMonths(4));
        when(eligible.getEndDate()).thenReturn(now.plusMonths(2));
        when(eligible.getEndedAt()).thenReturn(now.minusDays(3));

        RentalContract notYetEligible = mock(RentalContract.class);
        when(notYetEligible.getId()).thenReturn(32L);
        when(notYetEligible.getRoom()).thenReturn(room);
        when(notYetEligible.getOwner()).thenReturn(owner);
        when(notYetEligible.getRenter()).thenReturn(renter);
        when(notYetEligible.getStatus()).thenReturn(RentalContractStatus.TERMINATED);
        when(notYetEligible.getStartDate()).thenReturn(now.minusWeeks(2));
        when(notYetEligible.getEndDate()).thenReturn(now.plusMonths(10));
        when(notYetEligible.getEndedAt()).thenReturn(now.minusDays(1));

        when(rentalContractRepository.findByRenter_IdOrderByCreatedAtDescIdDesc(RENTER_ID))
                .thenReturn(List.of(eligible, notYetEligible));
        Review reviewed = new Review();
        reviewed.setId(REVIEW_ID);
        reviewed.setRentalContract(contract);
        when(reviewRepository.findByTenant_Id(RENTER_ID)).thenReturn(List.of(reviewed));

        var result = reviewService.listEligible(renterPrincipal);

        assertEquals(1, result.size());
        assertEquals(31L, result.get(0).contractId());
        assertTrue(result.get(0).eligible());
    }

    /* ---------- Uy tín chủ trọ ---------- */

    @Test
    void getSummary_mapsProjectionToResponse() {
        OwnerReviewSummary projection = mock(OwnerReviewSummary.class);
        when(projection.getTotalReviews()).thenReturn(9L);
        when(projection.getAverageRating()).thenReturn(4.5);
        when(projection.getFiveStars()).thenReturn(6L);
        when(projection.getFourStars()).thenReturn(2L);
        when(projection.getThreeStars()).thenReturn(1L);
        when(projection.getTwoStars()).thenReturn(0L);
        when(projection.getOneStars()).thenReturn(0L);
        when(reviewRepository.summarizeByOwner(OWNER_ID)).thenReturn(projection);

        OwnerReviewSummaryResponse response = reviewService.getSummary(OWNER_ID);

        assertEquals(OWNER_ID, response.ownerId());
        assertEquals(9, response.totalReviews());
        assertEquals(4.5, response.averageRating());
        assertEquals(6, response.fiveStars());
        assertEquals(2, response.fourStars());
        assertEquals(1, response.threeStars());
        assertEquals(0, response.twoStars());
        assertEquals(0, response.oneStars());
    }

    /* ---------- Kiểm duyệt Admin ---------- */

    @Test
    void moderate_hidesReviewWithoutDeletingData() {
        Review review = givenOwnReview();

        reviewService.moderate(REVIEW_ID, "HIDDEN");

        assertEquals("HIDDEN", review.getStatus());
        assertNotNull(review.getUpdatedAt());
        verify(reviewRepository).save(review);
    }
}
