package rentalhub_be.ai.dto;

/** Yêu cầu tìm phòng bằng ngôn ngữ tự nhiên. */
public record AiRoomSearchRequest(
        String message,
        Long conversationId,
        Integer page,
        Integer size) {
}
