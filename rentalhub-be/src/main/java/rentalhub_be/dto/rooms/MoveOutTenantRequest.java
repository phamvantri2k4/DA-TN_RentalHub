package rentalhub_be.dto.rooms;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;

/**
 * Ghi nhận người ở chung chuyển đi (move-out) mà không kết thúc hợp đồng.
 * Nếu người đó có phí phụ thu, hệ thống tự trừ đúng khoản phụ thu khỏi
 * giá thuê hiện tại của hợp đồng.
 */
public record MoveOutTenantRequest(

        @NotNull(message = "Vui lòng nhập ngày chuyển đi")
        LocalDateTime moveOutDate,

        @Size(max = 500, message = "Ghi chú tối đa 500 ký tự")
        String note) {

    public MoveOutTenantRequest {
        note = note == null ? null : note.trim();
    }
}
