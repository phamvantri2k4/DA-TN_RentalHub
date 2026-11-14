package rentalhub_be.ai.embedding;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Bọc một provider embedding "chính" (có thể gọi API ngoài) và tự động chuyển sang provider
 * cục bộ tất định khi provider chính lỗi (mạng/timeout/429/5xx/vector sai kích thước).
 *
 * <p>Danh tính trong {@link EmbeddingResult} luôn phản ánh provider thực sự tạo ra vector. Nhờ vậy
 * vector dự phòng cục bộ không bao giờ bị gắn nhãn là vector của API chính.</p>
 */
public class FallbackEmbeddingProvider implements EmbeddingProvider {

    private static final Logger logger = LoggerFactory.getLogger(FallbackEmbeddingProvider.class);

    private final EmbeddingProvider primary;
    private final EmbeddingProvider fallback;

    public FallbackEmbeddingProvider(EmbeddingProvider primary, EmbeddingProvider fallback) {
        this.primary = primary;
        this.fallback = fallback;
    }

    @Override
    public String model() {
        return primary.model();
    }

    @Override
    public int dimensions() {
        return primary.dimensions();
    }

    @Override
    public double[] embed(String text) {
        return embedResult(text).vector();
    }

    @Override
    public EmbeddingResult embedResult(String text) {
        try {
            double[] vector = primary.embed(text);
            if (vector != null && vector.length == primary.dimensions()) {
                return new EmbeddingResult(vector, primary.model(), vector.length);
            }
            logger.warn("[AI-Embedding] Provider chính trả vector sai kích thước (nhận {}, cần {}) — "
                    + "dùng vector dự phòng cục bộ", vector == null ? -1 : vector.length,
                    primary.dimensions());
        } catch (Exception exception) {
            logger.warn("[AI-Embedding] Provider chính lỗi ({}) — dùng vector dự phòng cục bộ",
                    exception.getMessage());
        }
        return fallback.embedResult(text);
    }

}
