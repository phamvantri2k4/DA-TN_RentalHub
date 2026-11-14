package rentalhub_be.ai.dto;

import java.util.List;

/** Hội thoại và các lượt chat đã lưu để khôi phục giao diện. */
public record AiSearchConversationHistory(Long id, List<AiSearchMessageResponse> messages) {
}
