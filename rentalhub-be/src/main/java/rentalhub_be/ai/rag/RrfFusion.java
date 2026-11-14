package rentalhub_be.ai.rag;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Reciprocal Rank Fusion (RRF) — hợp nhất thứ hạng của hai kênh truy xuất độc lập (cấu trúc và
 * vector) mà không cần chuẩn hoá thang điểm giữa chúng. Điểm của một tài liệu:
 *
 * <pre>score = Σ_i  weight_i / (k + rank_i + 1)</pre>
 *
 * với {@code k} (mặc định 60) làm giảm ảnh hưởng của các hạng đầu. Tài liệu xuất hiện cao ở cả
 * hai kênh sẽ được đẩy lên trên.
 */
public final class RrfFusion {

    /** Hằng số làm mượt chuẩn của RRF. */
    public static final int DEFAULT_K = 60;

    private RrfFusion() {
    }

    public static Map<Long, Double> fuse(List<Long> structuredOrder, List<Long> vectorOrder, int k) {
        Map<Long, Double> scores = new HashMap<>();
        int effectiveK = k <= 0 ? DEFAULT_K : k;
        accumulate(scores, structuredOrder, effectiveK, 1.0);
        accumulate(scores, vectorOrder, effectiveK, 1.0);
        return scores;
    }

    /** Chuẩn hoá điểm RRF thô về [0,1] theo giá trị lớn nhất (dùng để trộn vào điểm rerank). */
    public static Map<Long, Double> normalize(Map<Long, Double> rawScores) {
        if (rawScores == null || rawScores.isEmpty()) {
            return Map.of();
        }
        double max = rawScores.values().stream().mapToDouble(Double::doubleValue).max().orElse(0.0);
        if (max <= 0.0) {
            return Map.of();
        }
        Map<Long, Double> normalized = new HashMap<>(rawScores.size());
        for (Map.Entry<Long, Double> entry : rawScores.entrySet()) {
            normalized.put(entry.getKey(), entry.getValue() / max);
        }
        return normalized;
    }

    private static void accumulate(Map<Long, Double> scores, List<Long> order, int k, double weight) {
        if (order == null) {
            return;
        }
        for (int rank = 0; rank < order.size(); rank++) {
            Long id = order.get(rank);
            if (id == null) {
                continue;
            }
            scores.merge(id, weight / (k + rank + 1), Double::sum);
        }
    }
}
