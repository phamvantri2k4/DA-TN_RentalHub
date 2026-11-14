package rentalhub_be.ai.index;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rentalhub_be.ai.embedding.EmbeddingMath;
import rentalhub_be.ai.embedding.EmbeddingProvider;
import rentalhub_be.ai.rag.SearchDocument;
import rentalhub_be.common.constant.HostelStatus;
import rentalhub_be.common.constant.PostStatus;
import rentalhub_be.common.constant.RoomStatus;
import rentalhub_be.entities.Hostel;
import rentalhub_be.entities.Post;
import rentalhub_be.entities.Room;
import rentalhub_be.repository.AmenityRepository;
import rentalhub_be.repository.PostRepository;
import rentalhub_be.repository.PostSearchDocumentRepository;
import rentalhub_be.repository.RoomAmenityRepository;
import rentalhub_be.entities.PostSearchDocument;
import tools.jackson.databind.json.JsonMapper;

/**
 * Xây dựng & duy trì tài liệu embedding cho AI Search. Idempotent theo ContentHash: chỉ tính lại
 * embedding khi nội dung đổi. Mọi thay đổi tin đăng/phòng/nhà trọ đều có thể đồng bộ lại; khi lỗi
 * thì đánh dấu FAILED để scheduler retry.
 */
@Service
public class PostSearchDocumentService {

    private static final Logger logger = LoggerFactory.getLogger(PostSearchDocumentService.class);

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_SYNCED = "SYNCED";
    public static final String STATUS_FAILED = "FAILED";
    public static final String STATUS_INACTIVE = "INACTIVE";

    private final PostRepository postRepository;
    private final PostSearchDocumentRepository documentRepository;
    private final AmenityRepository amenityRepository;
    private final RoomAmenityRepository roomAmenityRepository;
    private final EmbeddingProvider embeddingProvider;
    private final JsonMapper jsonMapper;

    public PostSearchDocumentService(
            PostRepository postRepository,
            PostSearchDocumentRepository documentRepository,
            AmenityRepository amenityRepository,
            RoomAmenityRepository roomAmenityRepository,
            EmbeddingProvider embeddingProvider,
            JsonMapper jsonMapper) {
        this.postRepository = postRepository;
        this.documentRepository = documentRepository;
        this.amenityRepository = amenityRepository;
        this.roomAmenityRepository = roomAmenityRepository;
        this.embeddingProvider = embeddingProvider;
        this.jsonMapper = jsonMapper;
    }

    /** Index (hoặc tái index) một bài đăng; không thuộc phạm vi công khai thì đánh dấu INACTIVE. */
    @Transactional
    public void indexPost(Long postId) {
        if (postId == null) {
            return;
        }
        Post post = postRepository.findWithRelationsById(postId).orElse(null);
        if (post == null) {
            documentRepository.deleteById(postId);
            return;
        }

        if (!isPubliclyVisible(post)) {
            markInactiveByPostId(postId);
            return;
        }

        try {
            List<String> amenityNames = amenityNamesForRoom(post.getRoom().getId());
            SearchDocument searchDocument = buildSearchDocument(post, amenityNames);
            String document = searchDocument.pageContent();
            String metadata = serializeMetadata(searchDocument.metadata());
            String hash = sha256(document + "\n#meta#" + metadata);

            PostSearchDocument existing = documentRepository.findById(postId).orElse(null);
            if (existing != null
                    && hash.equals(existing.getContentHash())
                    && STATUS_SYNCED.equals(existing.getSyncStatus())
                    && expectedModel().equals(existing.getEmbeddingModel())
                    && embeddingProvider.dimensions() == existing.getDimensions()) {
                return;
            }

            var embedding = embeddingProvider.embedResult(document);
            if (existing != null
                    && hash.equals(existing.getContentHash())
                    && STATUS_SYNCED.equals(existing.getSyncStatus())
                    && embedding.model().equals(existing.getEmbeddingModel())
                    && embedding.dimensions() == existing.getDimensions()) {
                return;
            }

            PostSearchDocument entity = existing != null ? existing : new PostSearchDocument();
            entity.setId(postId);
            entity.setRoomId(post.getRoom().getId());
            entity.setContentHash(hash);
            entity.setDocument(document);
            entity.setMetadata(metadata);
            entity.setEmbedding(EmbeddingMath.encode(embedding.vector()));
            entity.setEmbeddingModel(embedding.model());
            entity.setDimensions(embedding.dimensions());
            entity.setSyncStatus(STATUS_SYNCED);
            entity.setLastError(null);
            entity.setSyncedAt(LocalDateTime.now());
            entity.setUpdatedAt(LocalDateTime.now());
            documentRepository.save(entity);
        } catch (RuntimeException exception) {
            logger.warn("[AI-Index] Index bài đăng {} lỗi: {}", postId, exception.getMessage());
            recordFailure(postId, post.getRoom().getId(), exception.getMessage());
        }
    }

    /** Đánh dấu tài liệu của bài đăng là INACTIVE (ẩn/ngừng công khai) mà không xoá lịch sử. */
    @Transactional
    public void markInactiveByPostId(Long postId) {
        documentRepository.findById(postId).ifPresent(entity -> {
            if (!STATUS_INACTIVE.equals(entity.getSyncStatus())) {
                entity.setSyncStatus(STATUS_INACTIVE);
                entity.setUpdatedAt(LocalDateTime.now());
                documentRepository.save(entity);
            }
        });
    }

    @Transactional
    public void deleteByPostId(Long postId) {
        if (postId != null && documentRepository.existsById(postId)) {
            documentRepository.deleteById(postId);
        }
    }

    @Transactional
    public void deleteByRoomId(Long roomId) {
        documentRepository.deleteByRoomId(roomId);
    }

    @Transactional
    public void markRoomInactive(Long roomId) {
        documentRepository.markInactiveByRoomId(roomId);
    }

    @Transactional
    public void deleteByHostelId(Long hostelId) {
        documentRepository.deleteByHostelId(hostelId);
    }

    @Transactional
    public void markHostelInactive(Long hostelId) {
        documentRepository.markInactiveByHostelId(hostelId);
    }

    /** Tái index toàn bộ bài đăng đang công khai; trả về số dòng đã xử lý. */
    @Transactional
    public int reindexAll() {
        List<Long> postIds = postRepository.findIdsByStatus(PostStatus.PUBLISHED);
        for (Long postId : postIds) {
            indexPost(postId);
        }
        return postIds.size();
    }

    /** Retry failed/outdated documents, recover missing public documents, and remove orphaned documents. */
    @Transactional
    public int syncPending() {
        Map<Long, PostSearchDocument> documentsById = new LinkedHashMap<>();
        List<PostSearchDocument> pending = documentRepository.findBySyncStatusIn(
                List.of(STATUS_PENDING, STATUS_FAILED));
        if (pending != null) {
            pending.forEach(document -> documentsById.put(document.getId(), document));
        }
        List<PostSearchDocument> outdated = documentRepository.findOutdatedBySyncStatusIn(
                List.of(STATUS_SYNCED), embeddingProvider.model(), embeddingProvider.dimensions());
        if (outdated != null) {
            outdated.forEach(document -> documentsById.put(document.getId(), document));
        }
        List<Long> orphanedPostIds = documentRepository.findOrphanedPostIds();
        if (orphanedPostIds != null) {
            for (Long postId : orphanedPostIds) {
                documentRepository.deleteById(postId);
            }
        }
        Set<Long> postIdsToIndex = new LinkedHashSet<>(documentsById.keySet());
        // Reconcile published posts to recover updates if an after-commit index event was lost.
        // indexPost uses the content hash to avoid regenerating unchanged embeddings.
        List<Long> publishedPostIds = postRepository.findIdsByStatus(PostStatus.PUBLISHED);
        if (publishedPostIds != null) {
            postIdsToIndex.addAll(publishedPostIds);
        }
        for (Long postId : postIdsToIndex) {
            indexPost(postId);
        }
        return postIdsToIndex.size();
    }

    /** Index lại mọi bài đăng của một phòng (khi phòng đổi giá/diện tích/trạng thái). */
    @Transactional
    public void indexPostsByRoomId(Long roomId) {
        if (roomId == null) {
            return;
        }
        for (Long postId : postRepository.findIdsByRoomId(roomId)) {
            indexPost(postId);
        }
    }

    /** Index lại mọi bài đăng của một nhà trọ (khi địa chỉ/toạ độ/tên nhà trọ đổi). */
    @Transactional
    public void indexPostsByHostelId(Long hostelId) {
        if (hostelId == null) {
            return;
        }
        for (Long postId : postRepository.findIdsByHostelId(hostelId)) {
            indexPost(postId);
        }
    }

    /** Nội dung tài liệu hoá bài đăng (dùng cho index và cho tính embedding khi tìm kiếm). */
    public String buildDocument(Post post, List<String> amenityNames) {
        Room room = post.getRoom();
        StringBuilder builder = new StringBuilder();
        append(builder, post.getTitle());
        append(builder, room.getName());
        append(builder, post.getDescription());
        append(builder, room.getDescription());
        append(builder, room.getHostel().getName());
        append(builder, room.getHostel().getAddress());
        append(builder, room.getHostel().getWard());
        append(builder, room.getHostel().getProvince());
        if (room.getPrice() != null) {
            append(builder, "giá " + room.getPrice().toPlainString() + " đồng");
        }
        if (room.getArea() != null) {
            append(builder, "diện tích " + room.getArea().toPlainString() + " m2");
        }
        if (amenityNames != null && !amenityNames.isEmpty()) {
            append(builder, "tiện ích " + String.join(" ", amenityNames));
        }
        return builder.toString().trim();
    }

    /**
     * Dựng tài liệu tìm kiếm đầy đủ: {@code pageContent} (văn bản để embedding) + {@code metadata}
     * (các trường định danh/lọc). Đây là bước Document Ingestion của pipeline RAG; dùng chung cho cả
     * lúc ghi chỉ mục và khi cần tái tạo nội dung.
     */
    public SearchDocument buildSearchDocument(Post post, List<String> amenityNames) {
        return new SearchDocument(
                "room-post-" + post.getId(),
                buildDocument(post, amenityNames),
                buildMetadata(post, amenityNames));
    }

    /** Metadata định danh/lọc của tài liệu — luôn lấy từ dữ liệu thật (MySQL). */
    public Map<String, Object> buildMetadata(Post post, List<String> amenityNames) {
        Room room = post.getRoom();
        Hostel hostel = room.getHostel();
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("postId", post.getId());
        metadata.put("roomId", room.getId());
        metadata.put("ownerId", hostel.getOwner() == null ? null : hostel.getOwner().getId());
        metadata.put("title", post.getTitle());
        metadata.put("roomName", room.getName());
        metadata.put("price", room.getPrice());
        metadata.put("area", room.getArea());
        metadata.put("deposit", room.getDeposit());
        metadata.put("amenities", amenityNames == null ? List.of() : amenityNames);
        metadata.put("address", joinAddress(hostel));
        metadata.put("ward", hostel.getWard());
        metadata.put("province", hostel.getProvince());
        metadata.put("latitude", hostel.getLatitude());
        metadata.put("longitude", hostel.getLongitude());
        metadata.put("postStatus", post.getStatus());
        metadata.put("roomStatus", room.getStatus());
        metadata.put("hostelStatus", hostel.getStatus());
        metadata.put("visibility", "PUBLIC");
        return metadata;
    }

    private String joinAddress(Hostel hostel) {
        List<String> parts = new ArrayList<>();
        for (String part : new String[] {hostel.getAddress(), hostel.getWard(), hostel.getProvince()}) {
            if (part != null && !part.isBlank()) {
                parts.add(part.trim());
            }
        }
        return String.join(", ", parts);
    }

    private String serializeMetadata(Map<String, Object> metadata) {
        try {
            return jsonMapper.writeValueAsString(metadata);
        } catch (Exception exception) {
            logger.warn("[AI-Index] Không serialize được metadata: {}", exception.getMessage());
            return "{}";
        }
    }

    /** Tài liệu dự phòng khi chưa có dòng index — dùng để tính embedding tạm khi tìm kiếm. */
    @Transactional(readOnly = true)
    public String documentFor(Post post) {
        return buildDocument(post, amenityNamesForRoom(post.getRoom().getId()));
    }

    public double[] embed(String text) {
        return embeddingProvider.embed(text);
    }

    private String expectedModel() {
        return embeddingProvider.model();
    }

    private boolean isPubliclyVisible(Post post) {
        Room room = post.getRoom();
        if (room == null || room.getHostel() == null) {
            return false;
        }
        return PostStatus.PUBLISHED.equals(post.getStatus())
                && RoomStatus.AVAILABLE.equals(room.getStatus())
                && HostelStatus.ACTIVE.equals(room.getHostel().getStatus());
    }

    private List<String> amenityNamesForRoom(Long roomId) {
        List<Long> amenityIds = roomAmenityRepository.findByRoomId(roomId).stream()
                .map(item -> item.getAmenityId())
                .toList();
        if (amenityIds.isEmpty()) {
            return List.of();
        }
        List<String> names = new ArrayList<>();
        for (var amenity : amenityRepository.findAllById(amenityIds)) {
            names.add(amenity.getName());
        }
        return names;
    }

    private void recordFailure(Long postId, Long roomId, String message) {
        PostSearchDocument entity = documentRepository.findById(postId).orElseGet(PostSearchDocument::new);
        entity.setId(postId);
        entity.setRoomId(roomId);
        if (entity.getContentHash() == null) {
            entity.setContentHash("pending");
        }
        if (entity.getDocument() == null) {
            entity.setDocument("");
        }
        if (entity.getEmbeddingModel() == null) {
            entity.setEmbeddingModel(expectedModel());
        }
        entity.setSyncStatus(STATUS_FAILED);
        entity.setLastError(truncate(message));
        entity.setUpdatedAt(LocalDateTime.now());
        documentRepository.save(entity);
    }

    private void append(StringBuilder builder, String value) {
        if (value == null || value.isBlank()) {
            return;
        }
        if (builder.length() > 0) {
            builder.append('\n');
        }
        builder.append(value.trim());
    }

    private String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder(hashed.length * 2);
            for (byte item : hashed) {
                builder.append(Character.forDigit((item >> 4) & 0xF, 16));
                builder.append(Character.forDigit(item & 0xF, 16));
            }
            return builder.toString();
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 không khả dụng", exception);
        }
    }

    private String truncate(String message) {
        if (message == null) {
            return "Lỗi không xác định";
        }
        return message.length() <= 500 ? message : message.substring(0, 500);
    }
}
