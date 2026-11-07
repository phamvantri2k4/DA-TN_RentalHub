package rentalhub_be.dto.chat;

import jakarta.validation.constraints.NotNull;

/**
 * Yêu cầu tạo/mở hội thoại chat cho một tin đăng. Người thuê hiện tại tự suy
 * ra từ token; client chỉ cần gửi postId.
 */
public record CreateConversationRequest(

        @NotNull(message = "Vui lòng chọn tin đăng cần nhắn tin")
        Long postId) {
}
