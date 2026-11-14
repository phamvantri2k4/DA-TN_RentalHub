package rentalhub_be.dto.posts;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Một phòng trong màn quản lý tin đăng theo phòng: thông tin phòng kèm tin đăng
 * hiện tại của phòng (tin đang hoạt động nếu có, ngược lại tin mới nhất) hoặc
 * {@code null} khi phòng chưa từng đăng tin.
 */
public record RoomListingManagementResponse(
        Long roomId,
        String roomName,
        String roomStatus,
        BigDecimal price,
        BigDecimal deposit,
        BigDecimal area,
        Long hostelId,
        String hostelName,
        Listing listing) {

    public record Listing(
            Long id,
            String title,
            String status,
            String coverImageUrl,
            LocalDateTime updatedAt) {
    }
}
