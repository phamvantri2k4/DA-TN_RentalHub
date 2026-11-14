package rentalhub_be.ai.index;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Ở lần khởi động, thử lại tài liệu lỗi/cũ, dọn tài liệu mồ côi và index bài đăng đang công khai còn thiếu.
 */
@Component
@Order(10)
public class AiSearchBootstrapIndexer implements ApplicationRunner {

    private static final Logger logger = LoggerFactory.getLogger(AiSearchBootstrapIndexer.class);

    private final PostSearchDocumentService postSearchDocumentService;

    public AiSearchBootstrapIndexer(PostSearchDocumentService postSearchDocumentService) {
        this.postSearchDocumentService = postSearchDocumentService;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            int synchronizedDocuments = postSearchDocumentService.syncPending();
            if (synchronizedDocuments > 0) {
                logger.info("[AI-Index] Khởi động: đã đồng bộ/khôi phục {} tài liệu.",
                        synchronizedDocuments);
            }
        } catch (Exception exception) {
            logger.warn("[AI-Index] Khởi động index thất bại: {}", exception.getMessage());
        }
    }
}
