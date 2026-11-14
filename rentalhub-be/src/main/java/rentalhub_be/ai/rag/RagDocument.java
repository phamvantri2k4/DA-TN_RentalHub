package rentalhub_be.ai.rag;

import java.math.BigDecimal;
import java.util.List;

/**
 * Một tài liệu đã được truy xuất và rerank, sẵn sàng đưa vào RAG Context cho LLM. Mọi trường đều
 * lấy từ dữ liệu thật trong MySQL (thông qua Post/Room/Hostel), không có giá trị nào do LLM tạo.
 */
public record RagDocument(
        Long postId,
        Long roomId,
        Long ownerId,
        String title,
        String roomName,
        String description,
        BigDecimal price,
        BigDecimal area,
        String address,
        List<String> amenities,
        Double distanceKm,
        String distanceBasis,
        List<String> reasons,
        double matchScore,
        double semanticScore) {

    public RagDocument {
        amenities = amenities == null ? List.of() : List.copyOf(amenities);
        reasons = reasons == null ? List.of() : List.copyOf(reasons);
    }
}
