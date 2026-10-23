package rentalhub_be.dto.rooms;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record ReorderRoomImagesRequest(

        @NotEmpty(message = "Danh sách ảnh không được để trống")
        @Size(max = 10, message = "Số lượng ảnh tối đa là 10")
        List<@NotNull(message = "Mã ảnh không hợp lệ") Long> imageIds) {
}
