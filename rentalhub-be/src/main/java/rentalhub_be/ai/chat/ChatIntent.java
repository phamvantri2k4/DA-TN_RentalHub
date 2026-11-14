package rentalhub_be.ai.chat;

/** Ý định của một lượt chat với trợ lý tìm phòng. */
public enum ChatIntent {
    SEARCH_ROOM,
    MODIFY_SEARCH,
    ASK_ROOM_INFO,
    COMPARE_ROOMS,
    GENERAL_QUESTION,
    GREETING,
    OUT_OF_SCOPE,
    OTHER
}
