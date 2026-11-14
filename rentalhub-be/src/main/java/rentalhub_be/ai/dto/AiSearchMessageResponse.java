package rentalhub_be.ai.dto;

import java.time.LocalDateTime;

/** Một tin nhắn đã lưu trong hội thoại AI tìm phòng. */
public record AiSearchMessageResponse(
        Long id,
        String role,
        String content,
        LocalDateTime createdAt,
        AiSearchCriteriaDto criteria,
        Integer resultCount,
        AiRoomSearchResponse response) {
}
