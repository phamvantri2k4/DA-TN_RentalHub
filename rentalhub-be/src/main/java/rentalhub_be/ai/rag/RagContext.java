package rentalhub_be.ai.rag;

import java.util.List;

/**
 * Ngữ cảnh RAG được truyền vào LLM: nội dung các tài liệu ĐÃ TRUY XUẤT và danh sách Post ID hợp lệ
 * (dùng để kiểm chứng câu trả lời, chống việc LLM bịa ID không tồn tại).
 */
public record RagContext(
        String userQuery,
        String documentsBlock,
        List<Long> validPostIds,
        int documentCount,
        boolean hasDocuments) {

    public RagContext {
        validPostIds = validPostIds == null ? List.of() : List.copyOf(validPostIds);
    }

    public static RagContext empty() {
        return new RagContext(null, "", List.of(), 0, false);
    }
}
