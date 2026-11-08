package rentalhub_be.repository;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import rentalhub_be.entities.PostReport;

public interface PostReportRepository extends JpaRepository<PostReport, Long> {

    /** Một người chỉ báo cáo một tin đăng một lần — dùng chặn trùng khi tạo. */
    boolean existsByPost_IdAndReporter_Id(Long postId, Long reporterId);

    /** Báo cáo + đầy đủ quan hệ để kiểm tra quyền và hiển thị. */
    @EntityGraph(attributePaths = {
        "post", "post.room", "post.room.hostel", "post.room.hostel.owner", "reporter", "reviewedBy"
    })
    Optional<PostReport> findWithRelationsById(Long id);

    /** Danh sách báo cáo cho admin, lọc theo trạng thái, mới trước. */
    @EntityGraph(attributePaths = {
        "post", "post.room", "post.room.hostel", "post.room.hostel.owner", "reporter", "reviewedBy"
    })
    Page<PostReport> findByStatusOrderByCreatedAtDescIdDesc(String status, Pageable pageable);

    /** Danh sách tất cả báo cáo cho admin (không lọc trạng thái), mới trước. */
    @EntityGraph(attributePaths = {
        "post", "post.room", "post.room.hostel", "post.room.hostel.owner", "reporter", "reviewedBy"
    })
    Page<PostReport> findAllByOrderByCreatedAtDescIdDesc(Pageable pageable);

    /** Báo cáo do một người đã gửi (trang "Báo cáo của tôi"). */
    @EntityGraph(attributePaths = {
        "post", "post.room", "post.room.hostel", "reporter", "reviewedBy"
    })
    Page<PostReport> findByReporter_IdOrderByCreatedAtDescIdDesc(Long reporterId, Pageable pageable);
}
