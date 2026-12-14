package rentalhub_be.dto.posts;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.util.Locale;

/**
 * Trạng thái Admin được phép đặt cho một bài đăng trong luồng kiểm duyệt:
 * duyệt ({@code PUBLISHED}), từ chối ({@code REJECTED}), ẩn ({@code HIDDEN}) hoặc trả về
 * chờ duyệt ({@code PENDING_REVIEW}).
 *
 * <p>Tách riêng khỏi {@link UpdatePostStatusRequest} (chỉ cho chủ trọ ẩn/hiện) để không mở
 * rộng quyền của chủ trọ ngoài ý muốn.</p>
 */
public record AdminPostStatusRequest(

        @NotBlank(message = "Trạng thái không được để trống")
        @Pattern(regexp = "^(PENDING_REVIEW|PUBLISHED|HIDDEN|REJECTED)$",
                message = "Trạng thái chỉ nhận giá trị PENDING_REVIEW, PUBLISHED, HIDDEN hoặc REJECTED")
        String status) {

    public AdminPostStatusRequest {
        status = status == null ? null : status.trim().toUpperCase(Locale.ROOT);
    }
}
