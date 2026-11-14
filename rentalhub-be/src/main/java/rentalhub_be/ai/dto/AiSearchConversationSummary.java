package rentalhub_be.ai.dto;

import java.time.LocalDateTime;

/** Hội thoại AI để hiển thị trong danh sách lịch sử. */
public record AiSearchConversationSummary(
        Long id,
        String title,
        String preview,
        LocalDateTime updatedAt,
        Long messageCount) {
}
