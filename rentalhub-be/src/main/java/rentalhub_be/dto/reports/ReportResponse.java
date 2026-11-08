package rentalhub_be.dto.reports;

import java.time.LocalDateTime;

/**
 * Báo cáo trong danh sách admin và chi tiết: tin đăng bị báo cáo, người gửi,
 * trạng thái xử lý và người xử lý.
 */
public record ReportResponse(
        Long id,
        Long postId,
        String postTitle,
        Long roomId,
        String roomName,
        String hostelName,
        Long ownerId,
        String ownerName,
        Long reporterId,
        String reporterName,
        String reason,
        String description,
        String status,
        Long reviewedById,
        String reviewedByName,
        String reviewNote,
        LocalDateTime createdAt,
        LocalDateTime reviewedAt) {
}
