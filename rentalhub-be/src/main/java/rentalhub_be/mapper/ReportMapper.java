package rentalhub_be.mapper;

import org.springframework.stereotype.Component;
import rentalhub_be.dto.reports.ReportResponse;
import rentalhub_be.entities.Post;
import rentalhub_be.entities.PostReport;
import rentalhub_be.entities.Room;
import rentalhub_be.entities.User;

/** Chuyển đổi báo cáo tin đăng sang DTO hiển thị. */
@Component
public class ReportMapper {

    public ReportResponse toResponse(PostReport report) {
        Post post = report.getPost();
        Room room = post.getRoom();
        User owner = room.getHostel().getOwner();
        User reviewedBy = report.getReviewedBy();

        return new ReportResponse(
                report.getId(),
                post.getId(),
                post.getTitle(),
                room.getId(),
                room.getName(),
                room.getHostel().getName(),
                owner != null ? owner.getId() : null,
                owner != null ? owner.getFullName() : null,
                report.getReporter().getId(),
                report.getReporter().getFullName(),
                report.getReason(),
                report.getDescription(),
                report.getStatus(),
                reviewedBy != null ? reviewedBy.getId() : null,
                reviewedBy != null ? reviewedBy.getFullName() : null,
                report.getReviewNote(),
                report.getCreatedAt(),
                report.getReviewedAt());
    }
}
