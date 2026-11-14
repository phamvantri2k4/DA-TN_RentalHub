package rentalhub_be.dto.rooms;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Thay thế toàn bộ tiện ích của một phòng bằng tập mã tiện ích gửi lên (mã từ danh mục
 * {@code Amenities}). Danh sách rỗng nghĩa là bỏ hết tiện ích.
 */
public record UpdateRoomAmenitiesRequest(

        @NotNull(message = "Vui lòng gửi danh sách tiện ích (có thể để rỗng để bỏ hết)")
        @Size(max = 50, message = "Tối đa 50 tiện ích mỗi phòng")
        List<String> amenities) {
}
