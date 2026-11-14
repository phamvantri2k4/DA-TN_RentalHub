package rentalhub_be.ai.rag;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import rentalhub_be.ai.embedding.EmbeddingMath;
import rentalhub_be.ai.embedding.EmbeddingProvider;
import rentalhub_be.ai.index.PostSearchDocumentService;
import rentalhub_be.common.constant.HostelStatus;
import rentalhub_be.common.constant.PostStatus;
import rentalhub_be.common.constant.RoomStatus;
import rentalhub_be.entities.Post;
import rentalhub_be.entities.PostSearchDocument;
import rentalhub_be.repository.PostRepository;
import rentalhub_be.repository.PostSearchDocumentRepository;

/**
 * Truy xuất ngữ nghĩa từ Vector Store đã lưu thực tế (bảng {@code PostSearchDocuments} trong MySQL,
 * không phải collection trong bộ nhớ Java). Vector được tính offline lúc ingest và đọc lại khi tìm
 * kiếm; chỉ các tài liệu có {@code EmbeddingModel} khớp provider hiện tại mới được so khớp để tránh
 * so sánh các không gian vector khác nhau.
 *
 * <p>Hệ thống chưa có chỉ mục ANN nên việc chấm điểm là quét tuyến tính toàn bộ tài liệu SYNCED —
 * chấp nhận được ở quy mô đồ án và được công bố rõ trong phần hạn chế.</p>
 */
public class VectorRetriever {

    private static final Logger logger = LoggerFactory.getLogger(VectorRetriever.class);

    private final PostSearchDocumentRepository documentRepository;
    private final PostRepository postRepository;
    private final EmbeddingProvider embeddingProvider;

    public VectorRetriever(PostSearchDocumentRepository documentRepository,
            PostRepository postRepository, EmbeddingProvider embeddingProvider) {
        this.documentRepository = documentRepository;
        this.postRepository = postRepository;
        this.embeddingProvider = embeddingProvider;
    }

    /**
     * Truy xuất {@code topK} bài đăng công khai gần truy vấn nhất theo cosine.
     *
     * @return danh sách giảm dần theo cosine, chỉ gồm bài đăng vẫn đang công khai theo MySQL.
     */
    public List<VectorHit> retrieve(double[] queryVector, String model, int topK) {
        return retrieve(queryVector, model, topK, null);
    }

    public List<VectorHit> retrieve(double[] queryVector, String model, int topK, Set<Long> eligiblePostIds) {
        if (queryVector == null || queryVector.length == 0 || model == null || model.isBlank()) {
            return List.of();
        }
        List<PostSearchDocument> documents =
                documentRepository.findBySyncStatusIn(List.of(PostSearchDocumentService.STATUS_SYNCED));
        if (documents == null || documents.isEmpty()) {
            return List.of();
        }

        List<VectorHit> hits = new ArrayList<>();
        for (PostSearchDocument document : documents) {
            String embedding = document.getEmbedding();
            if (embedding == null || embedding.isBlank()) {
                continue;
            }
            if (!model.equals(document.getEmbeddingModel())) {
                continue;
            }
            if (eligiblePostIds != null && !eligiblePostIds.contains(document.getId())) {
                continue;
            }
            try {
                double[] vector = EmbeddingMath.decode(embedding);
                if (vector.length == 0 || vector.length != queryVector.length
                        || vector.length != document.getDimensions()) {
                    continue;
                }
                hits.add(new VectorHit(document.getId(), EmbeddingMath.cosine(queryVector, vector)));
            } catch (IllegalArgumentException exception) {
                logger.warn("[AI-RAG] Bỏ qua vector không hợp lệ của bài đăng {}", document.getId());
            }
        }
        if (hits.isEmpty()) {
            return List.of();
        }

        hits.sort(Comparator.comparingDouble(VectorHit::cosine).reversed()
                .thenComparing(VectorHit::postId));
        hits = filterPublic(hits);
        int limit = Math.max(1, topK);
        if (hits.size() > limit) {
            hits = new ArrayList<>(hits.subList(0, limit));
        }
        return hits;
    }

    String model() {
        return embeddingProvider.model();
    }

    public List<VectorHit> retrieve(double[] queryVector, int topK) {
        return retrieve(queryVector, embeddingProvider.model(), topK);
    }

    public List<VectorHit> retrieve(double[] queryVector, int topK, Set<Long> eligiblePostIds) {
        return retrieve(queryVector, embeddingProvider.model(), topK, eligiblePostIds);
    }

    private List<VectorHit> filterPublic(List<VectorHit> hits) {
        List<Long> ids = hits.stream().map(VectorHit::postId).toList();
        Map<Long, Post> posts = postRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Post::getId, post -> post, (a, b) -> a));
        List<VectorHit> publicHits = new ArrayList<>(hits.size());
        for (VectorHit hit : hits) {
            Post post = posts.get(hit.postId());
            if (post != null && isPublic(post)) {
                publicHits.add(hit);
            }
        }
        if (publicHits.size() != hits.size()) {
            logger.debug("[AI-RAG] Loại {} tài liệu không còn công khai khỏi kết quả vector",
                    hits.size() - publicHits.size());
        }
        return publicHits;
    }

    private boolean isPublic(Post post) {
        if (post.getRoom() == null || post.getRoom().getHostel() == null) {
            return false;
        }
        return PostStatus.PUBLISHED.equals(post.getStatus())
                && RoomStatus.AVAILABLE.equals(post.getRoom().getStatus())
                && HostelStatus.ACTIVE.equals(post.getRoom().getHostel().getStatus());
    }
}
