package rentalhub_be.ai.dto;

import java.util.List;

/** Kết quả trả về của một lượt AI Search: phản hồi + tiêu chí + danh sách phòng thật. */
public record AiRoomSearchResponse(
        Long conversationId,
        String answer,
        AiSearchCriteriaDto criteria,
        List<String> unmetCriteria,
        boolean nearMatch,
        boolean locationRequested,
        boolean locationResolved,
        List<AiRoomResultDto> results,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean hasMore,
        String engine,
        int retrievedDocuments) {
}
