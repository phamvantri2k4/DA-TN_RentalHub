package rentalhub_be.ai.index;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Bộ lập lịch retry tài liệu lỗi, cập nhật model cũ, khôi phục tài liệu công khai còn thiếu và dọn tài liệu mồ côi.
 */
@Component
public class AiSearchRetryScheduler {

    private static final Logger logger = LoggerFactory.getLogger(AiSearchRetryScheduler.class);

    private final PostSearchDocumentService postSearchDocumentService;

    public AiSearchRetryScheduler(PostSearchDocumentService postSearchDocumentService) {
        this.postSearchDocumentService = postSearchDocumentService;
    }

    @Scheduled(
            initialDelayString = "${ai.search.retry-initial-delay-ms:60000}",
            fixedDelayString = "${ai.search.retry-interval-ms:300000}")
    public void retryPending() {
        try {
            int retried = postSearchDocumentService.syncPending();
            if (retried > 0) {
                logger.info("[AI-Sync] Đã đồng bộ/khôi phục {} tài liệu chỉ mục.", retried);
            }
        } catch (Exception exception) {
            logger.warn("[AI-Sync] Lần thử lại theo lịch thất bại: {}", exception.getMessage());
        }
    }
}
