package rentalhub_be.services.impl;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rentalhub_be.common.constant.RentalContractStatus;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.config.AuthPrincipal;
import rentalhub_be.dto.reviews.ContractReviewEligibilityResponse;
import rentalhub_be.dto.reviews.CreateReviewRequest;
import rentalhub_be.dto.reviews.OwnerReviewSummaryResponse;
import rentalhub_be.dto.reviews.ReviewResponse;
import rentalhub_be.dto.reviews.UpdateReviewRequest;
import rentalhub_be.entities.RentalContract;
import rentalhub_be.entities.Review;
import rentalhub_be.mapper.ReviewMapper;
import rentalhub_be.repository.RentalContractRepository;
import rentalhub_be.repository.ReviewRepository;
import rentalhub_be.repository.ReviewRepository.OwnerReviewSummary;
import rentalhub_be.services.ReviewService;
import rentalhub_be.services.RoomReviewSummaryService;

@Service
public class ReviewServiceImpl implements ReviewService {

    /** Thời gian thuê thực tế tối thiểu để được đánh giá (theo tháng). */
    private static final int MIN_RENTAL_MONTHS = 3;

    /** Hợp đồng đã kết thúc thuê thực tế mới được đánh giá; TERMINATED là luồng trả phòng sớm. */
    private static final Set<String> REVIEWABLE_CONTRACT_STATUSES = Set.of(
            RentalContractStatus.COMPLETED, RentalContractStatus.TERMINATED);

    private static final String STATUS_VISIBLE = "VISIBLE";
    private static final String STATUS_HIDDEN = "HIDDEN";

    private final ReviewRepository reviewRepository;
    private final RentalContractRepository rentalContractRepository;
    private final ReviewMapper reviewMapper;
    private final RoomReviewSummaryService roomReviewSummaryService;

    public ReviewServiceImpl(ReviewRepository reviewRepository,
            RentalContractRepository rentalContractRepository, ReviewMapper reviewMapper,
            RoomReviewSummaryService roomReviewSummaryService) {
        this.reviewRepository = reviewRepository;
        this.rentalContractRepository = rentalContractRepository;
        this.reviewMapper = reviewMapper;
        this.roomReviewSummaryService = roomReviewSummaryService;
    }

    @Override
    @Transactional
    public ReviewResponse create(AuthPrincipal principal, CreateReviewRequest request) {
        RentalContract contract = rentalContractRepository.findById(request.rentalContractId())
                .orElseThrow(() -> new AppException(ErrorCode.REVIEW_CONTRACT_NOT_FOUND,
                        "Không tìm thấy hợp đồng thuê.", HttpStatus.NOT_FOUND));

        // Chỉ người thuê được ghi trong hợp đồng mới được đánh giá — 403 nếu đánh giá hộ người khác.
        if (!contract.getRenter().getId().equals(principal.userId())) {
            throw new AppException(ErrorCode.REVIEW_FORBIDDEN,
                    "Bạn chỉ có thể đánh giá hợp đồng thuê của chính mình.", HttpStatus.FORBIDDEN);
        }

        // Mỗi hợp đồng chỉ một đánh giá — chặn sớm trước khi tính điều kiện.
        if (reviewRepository.existsByRentalContract_Id(request.rentalContractId())) {
            throw new AppException(ErrorCode.REVIEW_ALREADY_EXISTS,
                    "Mỗi hợp đồng chỉ được đánh giá một lần.", HttpStatus.CONFLICT);
        }

        // OwnerId luôn suy ra từ hợp đồng; client không gửi và không được phép thao túng.
        // Hợp đồng chưa từng có hiệu lực (DRAFT/CANCELLED): không có kỳ thuê thực tế.
        if (RentalContractStatus.DRAFT.equals(contract.getStatus())
                || RentalContractStatus.CANCELLED.equals(contract.getStatus())) {
            throw new AppException(ErrorCode.REVIEW_NOT_ELIGIBLE,
                    "Hợp đồng chưa có hiệu lực hoặc đã bị huỷ, không thể đánh giá.", HttpStatus.CONFLICT);
        }

        EligibilityEvaluation evaluation = evaluate(contract, false);
        if (!evaluation.tenancyOk()) {
            throw new AppException(ErrorCode.REVIEW_TENANCY_TOO_SHORT,
                    "Bạn cần thuê thực tế tối thiểu 3 tháng trước khi đánh giá.", HttpStatus.BAD_REQUEST);
        }
        if (!evaluation.durationOk()) {
            throw new AppException(ErrorCode.REVIEW_TENANCY_TOO_SHORT,
                    "Thời hạn hợp đồng phải từ 3 tháng trở lên.", HttpStatus.BAD_REQUEST);
        }
        if (!evaluation.statusOk()) {
            throw new AppException(ErrorCode.REVIEW_NOT_ELIGIBLE,
                    "Chỉ có thể đánh giá sau khi kỳ thuê đã hoàn tất (trả phòng).", HttpStatus.CONFLICT);
        }

        Review review = new Review();
        review.setRentalContract(contract);
        review.setTenant(contract.getRenter());
        review.setOwner(contract.getOwner());
        review.setRoomId(contract.getRoom().getId());
        review.setRoomName(contract.getRoom().getName());
        review.setRating(request.rating());
        review.setOwnerRating(request.ownerRating());
        review.setComment(request.comment().trim());
        review.setStatus(STATUS_VISIBLE);
        review.setUpdatedAt(LocalDateTime.now());

        try {
            Review saved = reviewRepository.saveAndFlush(review);
            roomReviewSummaryService.markDirty(saved.getRoomId());
            return reviewMapper.toResponse(saved);
        } catch (DataIntegrityViolationException exception) {
            // Hai request đánh giá cùng hợp đồng gửi đồng thời: unique index chặn bản ghi thứ hai.
            throw new AppException(ErrorCode.REVIEW_ALREADY_EXISTS,
                    "Mỗi hợp đồng chỉ được đánh giá một lần.", HttpStatus.CONFLICT);
        }
    }

    @Override
    @Transactional
    public ReviewResponse update(AuthPrincipal principal, Long reviewId, UpdateReviewRequest request) {
        Review review = reviewRepository.findById(reviewId)
                .orElseThrow(() -> new AppException(ErrorCode.REVIEW_NOT_FOUND,
                        "Không tìm thấy đánh giá.", HttpStatus.NOT_FOUND));

        if (!review.getTenant().getId().equals(principal.userId())) {
            throw new AppException(ErrorCode.REVIEW_FORBIDDEN,
                    "Bạn chỉ có thể chỉnh sửa đánh giá của chính mình.", HttpStatus.FORBIDDEN);
        }

        boolean hasRating = request.rating() != null;
        boolean hasComment = request.comment() != null && !request.comment().isBlank();
        if (!hasRating && !hasComment) {
            throw new AppException(ErrorCode.REVIEW_VALIDATION_FAILED,
                    "Cần cung cấp số sao hoặc nội dung đánh giá mới.", HttpStatus.BAD_REQUEST);
        }

        if (hasRating) {
            review.setRating(request.rating());
        }
        if (request.ownerRating() != null) {
            review.setOwnerRating(request.ownerRating());
        }
        if (hasComment) {
            review.setComment(request.comment().trim());
        }
        review.setUpdatedAt(LocalDateTime.now());

        Review saved = reviewRepository.save(review);
        roomReviewSummaryService.markDirty(saved.getRoomId());
        return reviewMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public ContractReviewEligibilityResponse getEligibility(AuthPrincipal principal, Long contractId) {
        RentalContract contract = rentalContractRepository.findById(contractId)
                .orElseThrow(() -> new AppException(ErrorCode.REVIEW_CONTRACT_NOT_FOUND,
                        "Không tìm thấy hợp đồng thuê.", HttpStatus.NOT_FOUND));

        if (!contract.getRenter().getId().equals(principal.userId())) {
            throw new AppException(ErrorCode.REVIEW_FORBIDDEN,
                    "Bạn chỉ có thể kiểm tra hợp đồng thuê của chính mình.", HttpStatus.FORBIDDEN);
        }

        Optional<Review> existing = reviewRepository.findByRentalContract_Id(contractId);
        EligibilityEvaluation evaluation = evaluate(contract, existing.isPresent());
        return toEligibilityResponse(contract, evaluation, existing);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ContractReviewEligibilityResponse> listEligible(AuthPrincipal principal) {
        List<RentalContract> contracts = rentalContractRepository
                .findByRenter_IdOrderByCreatedAtDescIdDesc(principal.userId());
        Set<Long> reviewedContractIds = reviewRepository.findByTenant_Id(principal.userId()).stream()
                .map(review -> review.getRentalContract().getId())
                .collect(java.util.stream.Collectors.toSet());

        List<ContractReviewEligibilityResponse> result = new ArrayList<>();
        for (RentalContract contract : contracts) {
            EligibilityEvaluation evaluation = evaluate(contract, reviewedContractIds.contains(contract.getId()));
            if (evaluation.eligible()) {
                result.add(toEligibilityResponse(contract, evaluation, Optional.empty()));
            }
        }
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ReviewResponse> listByOwner(Long ownerId, Pageable pageable) {
        Page<Review> page = reviewRepository
                .findByOwner_IdAndStatusOrderByCreatedAtDescIdDesc(ownerId, STATUS_VISIBLE, pageable);
        return PageResponse.of(page.map(reviewMapper::toResponse));
    }

    @Override
    @Transactional(readOnly = true)
    public OwnerReviewSummaryResponse getSummary(Long ownerId) {
        OwnerReviewSummary summary = reviewRepository.summarizeByOwner(ownerId);
        return new OwnerReviewSummaryResponse(
                ownerId,
                summary.getTotalReviews() == null ? 0 : summary.getTotalReviews(),
                summary.getAverageRating() == null ? 0.0 : summary.getAverageRating(),
                orZero(summary.getFiveStars()),
                orZero(summary.getFourStars()),
                orZero(summary.getThreeStars()),
                orZero(summary.getTwoStars()),
                orZero(summary.getOneStars()),
                summary.getOwnerAverageRating() == null || summary.getOwnerAverageRating() == 0.0
                        ? null : summary.getOwnerAverageRating(),
                orZero(summary.getOwnerTotalRated()));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ReviewResponse> listMine(AuthPrincipal principal, Pageable pageable) {
        Page<Review> page = reviewRepository
                .findByTenant_IdOrderByCreatedAtDescIdDesc(principal.userId(), pageable);
        return PageResponse.of(page.map(reviewMapper::toResponse));
    }

    @Override
    @Transactional
    public ReviewResponse moderate(Long reviewId, String status) {
        Review review = reviewRepository.findById(reviewId)
                .orElseThrow(() -> new AppException(ErrorCode.REVIEW_NOT_FOUND,
                        "Không tìm thấy đánh giá.", HttpStatus.NOT_FOUND));

        // Kiểm duyệt chỉ ẩn/hiện — không xóa dữ liệu gốc, bảo toàn lịch sử để truy vết.
        review.setStatus(STATUS_HIDDEN.equals(status) ? STATUS_HIDDEN : STATUS_VISIBLE);
        review.setUpdatedAt(LocalDateTime.now());

        Review saved = reviewRepository.save(review);
        roomReviewSummaryService.markDirty(saved.getRoomId());
        return reviewMapper.toResponse(saved);
    }

    /**
     * Kiểm tra toàn bộ điều kiện đánh giá của một hợp đồng. Đã ở trong hợp đồng
     * được xác minh qua: trạng thái hợp đồng (đã có hiệu lực), thời hạn hợp đồng
     * (≥ 3 tháng) và thời gian thuê thực tế (từ move-in đến move-out thực tế —
     * {@code EndedAt} — hoặc đến hiện tại nếu đang còn ở).
     */
    private EligibilityEvaluation evaluate(RentalContract contract, boolean alreadyReviewed) {
        List<String> reasons = new ArrayList<>();

        String status = contract.getStatus();
        boolean statusOk = REVIEWABLE_CONTRACT_STATUSES.contains(status);
        if (!statusOk) {
            reasons.add("Chỉ có thể đánh giá sau khi kỳ thuê đã hoàn tất (trả phòng).");
        }

        boolean durationOk = contract.getEndDate() == null
                || !contract.getEndDate().isBefore(contract.getStartDate().plusMonths(MIN_RENTAL_MONTHS));
        if (!durationOk) {
            reasons.add("Thời hạn hợp đồng phải từ 3 tháng trở lên.");
        }

        // Thời gian thuê thực tế: move-out thực tế (EndedAt) nếu đã kết thúc, ngược lại tính đến hiện tại.
        LocalDateTime tenancyEnd = contract.getEndedAt() != null ? contract.getEndedAt() : LocalDateTime.now();
        long monthsRented = ChronoUnit.MONTHS.between(
                contract.getStartDate().toLocalDate(), tenancyEnd.toLocalDate());
        boolean tenancyOk = monthsRented >= MIN_RENTAL_MONTHS;
        if (!tenancyOk) {
            reasons.add("Bạn cần thuê thực tế tối thiểu 3 tháng trước khi đánh giá.");
        }

        if (alreadyReviewed) {
            reasons.add("Bạn đã đánh giá hợp đồng này.");
        }

        return new EligibilityEvaluation(
                statusOk && durationOk && tenancyOk && !alreadyReviewed,
                statusOk,
                durationOk,
                tenancyOk,
                Math.max(monthsRented, 0),
                alreadyReviewed,
                List.copyOf(reasons));
    }

    private ContractReviewEligibilityResponse toEligibilityResponse(
            RentalContract contract,
            EligibilityEvaluation evaluation,
            Optional<Review> existing) {
        return new ContractReviewEligibilityResponse(
                contract.getId(),
                evaluation.eligible(),
                contract.getRoom().getName(),
                contract.getRoom().getHostel().getName(),
                contract.getOwner().getId(),
                contract.getOwner().getFullName(),
                contract.getStartDate(),
                contract.getEndDate(),
                contract.getEndedAt(),
                evaluation.monthsRented(),
                MIN_RENTAL_MONTHS,
                evaluation.alreadyReviewed(),
                existing.map(Review::getId).orElse(null),
                evaluation.reasons());
    }

    private long orZero(Long value) {
        return value == null ? 0 : value;
    }

    private record EligibilityEvaluation(
            boolean eligible,
            boolean statusOk,
            boolean durationOk,
            boolean tenancyOk,
            long monthsRented,
            boolean alreadyReviewed,
            List<String> reasons) {
    }
}
