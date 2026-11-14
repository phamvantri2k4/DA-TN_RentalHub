package rentalhub_be.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Tài liệu embedding của từng bài đăng (1 dòng / 1 bài đăng) phục vụ AI Search.
 *
 * <p>Bảng này chỉ là dữ liệu phụ trợ: MySQL (Posts/Rooms/Hostels) vẫn là nguồn dữ liệu chuẩn
 * và mọi kết quả tìm kiếm đều được xác minh lại dữ liệu thật từ bảng chính. Nội dung embedding
 * có thể tái đồng bộ bất cứ lúc nào qua {@code POST /api/ai/room-search/reindex} hoặc
 * bộ lập lịch retry (dành cho các dòng SyncStatus = FAILED / PENDING).</p>
 */
@Entity
@Table(name = "PostSearchDocuments")
@Getter
@Setter
@NoArgsConstructor
public class PostSearchDocument {

    /** Khóa chính trùng PostId — một bài đăng chỉ có một tài liệu search. */
    @Id
    @Column(name = "PostId")
    private Long id;

    @Column(name = "RoomId", nullable = false)
    private Long roomId;

    /** SHA-256 mã hoá hex của nội dung document — dùng phát hiện thay đổi (idempotent). */
    @Column(name = "ContentHash", nullable = false, length = 64)
    private String contentHash;

    @Column(name = "Document", nullable = false, columnDefinition = "MEDIUMTEXT")
    private String document;

    /**
     * Metadata JSON của tài liệu (postId/roomId/ownerId/price/area/status/address/amenities...).
     * Tách biệt với {@link #document} (pageContent dùng để embedding). Có thể null với dữ liệu
     * cũ (V28) — hệ thống luôn xác minh lại từ MySQL nên không phụ thuộc cứng vào trường này.
     */
    @Column(name = "Metadata", columnDefinition = "MEDIUMTEXT")
    private String metadata;

    /** Vector embedding dạng JSON chuỗi thập phân; null nếu provider chỉ tính khi tìm kiếm. */
    @Column(name = "Embedding", columnDefinition = "MEDIUMTEXT")
    private String embedding;

    @Column(name = "EmbeddingModel", nullable = false, length = 100)
    private String embeddingModel;

    @Column(name = "Dimensions", nullable = false)
    private int dimensions;

    @Column(name = "SyncStatus", nullable = false, length = 20)
    private String syncStatus;

    @Column(name = "LastError", length = 500)
    private String lastError;

    @Column(name = "SyncedAt")
    private LocalDateTime syncedAt;

    @Column(name = "UpdatedAt", nullable = false)
    private LocalDateTime updatedAt;
}
