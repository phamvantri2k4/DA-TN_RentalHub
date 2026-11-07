package rentalhub_be.dto.chat;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Yêu cầu gửi một tin nhắn vào hội thoại. */
public record SendMessageRequest(

        @NotBlank(message = "Vui lòng nhập nội dung tin nhắn")
        @Size(max = 1000, message = "Nội dung tin nhắn tối đa 1000 ký tự")
        String content) {
}
