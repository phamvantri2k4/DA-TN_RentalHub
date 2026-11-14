package rentalhub_be.ai.rag;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import rentalhub_be.ai.model.SearchCriteria;
import rentalhub_be.entities.Hostel;
import rentalhub_be.entities.Post;

/**
 * Truy xuất lai (Hybrid Retrieval) kết hợp hai kênh độc lập:
 *
 * <ul>
 *   <li><b>Kênh cấu trúc</b> — các ứng viên đã qua điều kiện bắt buộc (giá/diện tích/tiện ích/khu
 *       vực/thời điểm công khai), xếp hạng theo tín hiệu cấu trúc (giá, tiện ích, độ đầy đủ, độ
 *       mới, khoảng cách).</li>
 *   <li><b>Kênh vector</b> — truy xuất ngữ nghĩa top-K từ Vector Store đã lưu.</li>
 * </ul>
 *
 * <p>Hai kênh được hợp nhất bằng {@link RrfFusion}. Kênh vector bị CHẶN bởi tập ứng viên cấu trúc
 * (hard gate), nên tương đồng ngữ nghĩa không bao giờ kéo một phòng vi phạm điều kiện bắt buộc vào
 * kết quả.</p>
 */
public class HybridRetriever {

    private final VectorRetriever vectorRetriever;
    private final int rrfK;
    private final int vectorTopK;

    public HybridRetriever(VectorRetriever vectorRetriever) {
        this(vectorRetriever, RrfFusion.DEFAULT_K, 50);
    }

    public HybridRetriever(VectorRetriever vectorRetriever, int rrfK, int vectorTopK) {
        this.vectorRetriever = vectorRetriever;
        this.rrfK = rrfK;
        this.vectorTopK = vectorTopK;
    }

    /** Thông tin truy vấn dùng chung cho cả hai kênh. */
    public record HybridQuery(
            double[] queryVector,
            SearchCriteria criteria,
            boolean locationResolved,
            Double latitude,
            Double longitude,
            Map<Long, List<String>> amenityNamesByRoom,
            Map<String, String> amenityNamesByCode,
            boolean amenityVerifiable) {
    }

    /** Kết quả truy xuất lai. */
    public record HybridResult(
            List<Long> structuredOrder,
            List<Long> vectorOrder,
            Map<Long, Double> vectorScores,
            Map<Long, Double> fusionScores,
            boolean vectorChannelUsed) {

        public static HybridResult empty() {
            return new HybridResult(List.of(), List.of(), Map.of(), Map.of(), false);
        }

        public double fusion(Long postId) {
            return fusionScores.getOrDefault(postId, 0.0);
        }

        public double vectorScore(Long postId) {
            return vectorScores.getOrDefault(postId, 0.0);
        }
    }

    public HybridResult retrieve(List<Post> candidates, HybridQuery query) {
        return retrieve(candidates, query, null);
    }

    public HybridResult retrieve(List<Post> candidates, HybridQuery query, String embeddingModel) {
        if (candidates == null || candidates.isEmpty()) {
            return HybridResult.empty();
        }

        List<Long> structuredOrder = candidates.stream()
                .sorted(Comparator.comparingDouble((Post post) -> structuredScore(post, query)).reversed()
                        .thenComparing(Post::getId))
                .map(Post::getId)
                .toList();

        Set<Long> candidateIds = new HashSet<>();
        for (Post post : candidates) {
            candidateIds.add(post.getId());
        }

        List<Long> vectorOrder = new ArrayList<>();
        Map<Long, Double> vectorScores = new java.util.LinkedHashMap<>();
        List<VectorHit> hits = embeddingModel == null
                ? vectorRetriever.retrieve(query.queryVector(), vectorTopK, candidateIds)
                : vectorRetriever.retrieve(query.queryVector(), embeddingModel, vectorTopK, candidateIds);
        for (VectorHit hit : hits) {
            if (candidateIds.contains(hit.postId())) {
                vectorOrder.add(hit.postId());
                vectorScores.put(hit.postId(), hit.cosine());
            }
        }

        Map<Long, Double> fused = RrfFusion.normalize(RrfFusion.fuse(structuredOrder, vectorOrder, rrfK));
        return new HybridResult(structuredOrder, vectorOrder, vectorScores, fused, !vectorOrder.isEmpty());
    }

    /** Điểm cấu trúc thuần (không dùng ngữ nghĩa) để tạo thứ hạng cho kênh RRF. */
    private double structuredScore(Post post, HybridQuery query) {
        SearchCriteria criteria = query.criteria();
        double price = Reranker.priceFit(post.getRoom().getPrice(), criteria);
        boolean amenityRequested = !criteria.amenities().isEmpty() && query.amenityVerifiable();
        double amenity = amenityRequested
                ? Reranker.amenityFit(post.getRoom().getId(), criteria,
                        query.amenityNamesByRoom(), query.amenityNamesByCode())
                : 0.0;
        double completeness = Reranker.completeness(post, post.getRoom().getHostel());
        double recency = Reranker.recency(post.getCreatedAt());

        Double distance = distanceKm(post, query);
        if (distance != null) {
            return amenityRequested
                    ? 0.30 * price + 0.25 * amenity + 0.15 * Reranker.distanceFit(distance, criteria.radiusKm())
                            + 0.20 * completeness + 0.10 * recency
                    : 0.45 * price + 0.25 * Reranker.distanceFit(distance, criteria.radiusKm())
                            + 0.20 * completeness + 0.10 * recency;
        }
        return amenityRequested
                ? 0.35 * price + 0.30 * amenity + 0.20 * completeness + 0.15 * recency
                : 0.55 * price + 0.30 * completeness + 0.15 * recency;
    }

    private Double distanceKm(Post post, HybridQuery query) {
        if (!query.locationResolved() || query.latitude() == null || query.longitude() == null) {
            return null;
        }
        Hostel hostel = post.getRoom().getHostel();
        if (hostel == null || hostel.getLatitude() == null || hostel.getLongitude() == null) {
            return null;
        }
        return rentalhub_be.ai.search.GeoUtil.haversineKm(
                query.latitude(), query.longitude(),
                hostel.getLatitude().doubleValue(), hostel.getLongitude().doubleValue());
    }
}
