package rentalhub_be.dto.chat;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Yêu cầu gửi một tin nhắn vào hội thoại. {@code postId} là tin đăng đang mở
 * trong cửa sổ chat (ngữ cảnh của tin nhắn); có thể bỏ trống để dùng ngữ cảnh
 * gần nhất của hội thoại.
 */
public record SendMessageRequest(

        @NotBlank(message = "Vui lòng nhập nội dung tin nhắn")
        @Size(max = 1000, message = "Nội dung tin nhắn tối đa 1000 ký tự")
        String content,

        Long postId) {

    /** Tương thích với client cũ chỉ gửi nội dung. */
    public SendMessageRequest(String content) {
        this(content, null);
    }
}
