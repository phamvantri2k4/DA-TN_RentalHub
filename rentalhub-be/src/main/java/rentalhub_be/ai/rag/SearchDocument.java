package rentalhub_be.ai.rag;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Một tài liệu tìm kiếm cho RAG. Tách rõ hai phần theo đúng chuẩn Metadata-aware RAG:
 *
 * <ul>
 *   <li>{@code pageContent} — văn bản dùng để embedding và truy xuất ngữ nghĩa.</li>
 *   <li>{@code metadata} — các trường định danh/lọc (postId, roomId, ownerId, price, area,
 *       status, address, amenities...).</li>
 * </ul>
 *
 * <p>MySQL vẫn là nguồn sự thật; tài liệu này chỉ là bản sao phục vụ Vector Store và có thể tái
 * đồng bộ bất cứ lúc nào từ dữ liệu thật.</p>
 */
public record SearchDocument(String id, String pageContent, Map<String, Object> metadata) {

    public SearchDocument {
        metadata = metadata == null
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(metadata));
    }

    public String metaString(String key) {
        Object value = metadata.get(key);
        return value == null ? null : String.valueOf(value);
    }

    public Long metaLong(String key) {
        Object value = metadata.get(key);
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value == null) {
            return null;
        }
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    public Double metaDouble(String key) {
        Object value = metadata.get(key);
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        if (value == null) {
            return null;
        }
        try {
            return Double.parseDouble(String.valueOf(value));
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    public List<String> metaStringList(String key) {
        Object value = metadata.get(key);
        if (value instanceof List<?> list) {
            return list.stream().map(String::valueOf).toList();
        }
        return List.of();
    }
}
