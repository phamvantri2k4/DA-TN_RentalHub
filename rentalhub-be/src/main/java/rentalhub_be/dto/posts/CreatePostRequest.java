package rentalhub_be.dto.posts;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreatePostRequest(

        @NotNull(message = "Vui lòng chọn phòng")
        Long roomId,

        @NotBlank(message = "Vui lòng nhập tiêu đề tin đăng")
        @Size(max = 200, message = "Tiêu đề tin đăng tối đa 200 ký tự")
        String title,

        @NotBlank(message = "Vui lòng nhập mô tả tin đăng")
        @Size(max = 2000, message = "Mô tả tin đăng tối đa 2000 ký tự")
        String description) {

    public CreatePostRequest {
        title = trim(title);
        description = trim(description);
    }

    private static String trim(String value) {
        return value == null ? null : value.trim();
    }
}
