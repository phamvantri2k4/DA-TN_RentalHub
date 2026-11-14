package rentalhub_be.ai.index;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Lắng nghe sự kiện đồng bộ chỉ mục và cập nhật tài liệu embedding bất đồng bộ SAU khi giao dịch
 * nghiệp vụ đã commit. Nhờ vậy, dữ liệu MySQL (nguồn sự thật) luôn được commit trước; nếu bước
 * index lỗi thì luồng chính không bị ảnh hưởng và bộ lập lịch sẽ thử lại các dòng FAILED/PENDING.
 */
@Component
public class AiSearchIndexListener {

    private static final Logger logger = LoggerFactory.getLogger(AiSearchIndexListener.class);

    private final PostSearchDocumentService postSearchDocumentService;

    public AiSearchIndexListener(PostSearchDocumentService postSearchDocumentService) {
        this.postSearchDocumentService = postSearchDocumentService;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onIndexEvent(AiSearchIndexEvent event) {
        if (event == null || event.id() == null) {
            return;
        }
        try {
            switch (event.type()) {
                case UPSERT_POST -> postSearchDocumentService.indexPost(event.id());
                case DELETE_POST -> postSearchDocumentService.deleteByPostId(event.id());
                case REINDEX_ROOM -> postSearchDocumentService.indexPostsByRoomId(event.id());
                case INACTIVE_ROOM -> postSearchDocumentService.markRoomInactive(event.id());
                case DELETE_ROOM -> postSearchDocumentService.deleteByRoomId(event.id());
                case REINDEX_HOSTEL -> postSearchDocumentService.indexPostsByHostelId(event.id());
                case INACTIVE_HOSTEL -> postSearchDocumentService.markHostelInactive(event.id());
                case DELETE_HOSTEL -> postSearchDocumentService.deleteByHostelId(event.id());
            }
        } catch (Exception exception) {
            // indexPost đã tự ghi nhận FAILED khi lỗi; các loại khác chỉ ghi log để không chặn.
            logger.warn("[AI-Sync] Đồng bộ chỉ mục thất bại ({} #{}): {}",
                    event.type(), event.id(), exception.getMessage());
        }
    }
}
