package rentalhub_be.repository;

import java.time.LocalDateTime;

/** Một dòng hội thoại trong danh sách lịch sử tìm phòng AI. */
public interface AiSearchConversationSummaryProjection {

    Long getId();

    String getTitle();

    String getPreview();

    LocalDateTime getUpdatedAt();

    Long getMessageCount();
}
