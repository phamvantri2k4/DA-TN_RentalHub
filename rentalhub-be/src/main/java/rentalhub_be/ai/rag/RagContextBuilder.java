package rentalhub_be.ai.rag;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Dựng RAG Context từ danh sách tài liệu đã truy xuất: nội dung THẬT, đã làm sạch (chống prompt
 * injection) và giới hạn độ dài. Đây là phần đưa "Retrieved Documents" vào ngữ cảnh của LLM.
 */
public final class RagContextBuilder {

    private static final int MAX_DESCRIPTION = 220;
    private static final int MAX_QUERY = 300;
    private static final int MAX_FIELD = 400;

    private RagContextBuilder() {
    }

    public static RagContext build(String userQuery, List<RagDocument> documents) {
        String safeQuery = PromptSanitizer.sanitize(userQuery, MAX_QUERY);
        if (documents == null || documents.isEmpty()) {
            return new RagContext(safeQuery, "", List.of(), 0, false);
        }

        StringBuilder block = new StringBuilder();
        List<Long> validIds = new ArrayList<>(documents.size());
        int index = 1;
        for (RagDocument document : documents) {
            validIds.add(document.postId());
            block.append("Tài liệu ").append(index++).append(":\n");
            line(block, "Post ID", document.postId());
            line(block, "Room ID", document.roomId());
            line(block, "Tiêu đề", document.title());
            line(block, "Tên phòng", document.roomName());
            line(block, "Giá", money(document.price()));
            line(block, "Diện tích", document.area() == null
                    ? null : document.area().toPlainString() + " m2");
            line(block, "Địa chỉ", document.address());
            line(block, "Tiện ích", document.amenities().isEmpty()
                    ? null : String.join(", ", document.amenities()));
            if (document.distanceKm() != null) {
                String basis = document.distanceBasis() == null ? "" : document.distanceBasis();
                line(block, "Khoảng cách", document.distanceKm() + " km" + (basis.isBlank()
                        ? "" : " (" + basis + ")"));
            } else {
                line(block, "Khoảng cách", "chưa xác minh");
            }
            line(block, "Lý do phù hợp", document.reasons().isEmpty()
                    ? null : String.join("; ", document.reasons()));
            line(block, "Mô tả", PromptSanitizer.sanitize(document.description(), MAX_DESCRIPTION));
            block.append('\n');
        }

        return new RagContext(safeQuery, block.toString().trim(), validIds, documents.size(), true);
    }

    private static void line(StringBuilder builder, String label, Object value) {
        if (value == null) {
            return;
        }
        String text = PromptSanitizer.sanitize(String.valueOf(value).trim(), MAX_FIELD);
        if (text.isEmpty()) {
            return;
        }
        builder.append("- ").append(label).append(": ").append(text).append('\n');
    }

    private static String money(BigDecimal amount) {
        if (amount == null) {
            return null;
        }
        return String.format("%,d", amount.longValue()).replace(',', '.') + "đ";
    }
}
