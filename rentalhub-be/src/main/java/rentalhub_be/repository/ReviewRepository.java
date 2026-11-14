package rentalhub_be.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import rentalhub_be.entities.Review;

public interface ReviewRepository extends JpaRepository<Review, Long> {

    Optional<Review> findByRentalContract_Id(Long rentalContractId);

    boolean existsByRentalContract_Id(Long rentalContractId);

    @EntityGraph(attributePaths = { "tenant" })
    org.springframework.data.domain.Page<Review> findByOwner_IdAndStatusOrderByCreatedAtDescIdDesc(
            Long ownerId, String status, org.springframework.data.domain.Pageable pageable);

    @EntityGraph(attributePaths = { "owner", "rentalContract" })
    org.springframework.data.domain.Page<Review> findByTenant_IdOrderByCreatedAtDescIdDesc(
            Long tenantId, org.springframework.data.domain.Pageable pageable);

    Optional<Review> findByTenant_IdAndRentalContract_Id(Long tenantId, Long rentalContractId);

    List<Review> findByTenant_Id(Long tenantId);

    /** Verified visible reviews are linked to a room through the historical snapshot. */
    @Query("""
            SELECT r FROM Review r
            WHERE r.roomId = :roomId AND r.status = 'VISIBLE'
            ORDER BY r.createdAt DESC, r.id DESC
            """)
    List<Review> findVisibleByRoomId(@Param("roomId") Long roomId);

    @Query("""
            SELECT COUNT(r) AS totalReviews,
                   AVG(r.rating) AS averageRating,
                   COALESCE(SUM(CASE WHEN r.rating = 1 THEN 1 ELSE 0 END), 0) AS oneStars,
                   COALESCE(SUM(CASE WHEN r.rating = 2 THEN 1 ELSE 0 END), 0) AS twoStars,
                   COALESCE(SUM(CASE WHEN r.rating = 3 THEN 1 ELSE 0 END), 0) AS threeStars,
                   COALESCE(SUM(CASE WHEN r.rating = 4 THEN 1 ELSE 0 END), 0) AS fourStars,
                   COALESCE(SUM(CASE WHEN r.rating = 5 THEN 1 ELSE 0 END), 0) AS fiveStars
            FROM Review r WHERE r.roomId = :roomId AND r.status = 'VISIBLE'
            """)
    RoomReviewStatistics summarizeVisibleByRoomId(@Param("roomId") Long roomId);

    interface RoomReviewStatistics {
        Long getTotalReviews();
        Double getAverageRating();
        Long getOneStars();
        Long getTwoStars();
        Long getThreeStars();
        Long getFourStars();
        Long getFiveStars();
    }

    /**
     * Thống kê đánh giá uy tín của một chủ trọ: tổng số, điểm trung bình và
     * phân bố số sao 1..5. Chỉ đếm review VISIBLE (review bị ẩn bởi kiểm duyệt
     * không tính vào uy tín nhưng vẫn giữ nguyên dữ liệu gốc).
     */
    @Query("""
            SELECT COUNT(r) AS totalReviews,
                   COALESCE(AVG(r.rating), 0.0) AS averageRating,
                   COALESCE(SUM(CASE WHEN r.rating = 5 THEN 1 ELSE 0 END), 0) AS fiveStars,
                   COALESCE(SUM(CASE WHEN r.rating = 4 THEN 1 ELSE 0 END), 0) AS fourStars,
                   COALESCE(SUM(CASE WHEN r.rating = 3 THEN 1 ELSE 0 END), 0) AS threeStars,
                   COALESCE(SUM(CASE WHEN r.rating = 2 THEN 1 ELSE 0 END), 0) AS twoStars,
                   COALESCE(SUM(CASE WHEN r.rating = 1 THEN 1 ELSE 0 END), 0) AS oneStars,
                   COALESCE(AVG(r.ownerRating), 0.0) AS ownerAverageRating,
                   COUNT(r.ownerRating) AS ownerTotalRated
            FROM Review r
            WHERE r.owner.id = :ownerId
              AND r.status = 'VISIBLE'
            """)
    OwnerReviewSummary summarizeByOwner(@Param("ownerId") Long ownerId);

    /** Projection kết quả thống kê — alias khớp tên getter của interface. */
    interface OwnerReviewSummary {

        Long getTotalReviews();

        Double getAverageRating();

        Long getFiveStars();

        Long getFourStars();

        Long getThreeStars();

        Long getTwoStars();

        Long getOneStars();

        Double getOwnerAverageRating();

        Long getOwnerTotalRated();
    }
}
