package rentalhub_be.ai.llm;

import java.util.Optional;

/**
 * Nhà cung cấp LLM tuỳ chọn. LLM chỉ được dùng để (a) gợi ý tiêu chí cấu trúc (được kiểm tra lại)
 * hoặc (b) diễn đạt lại phần tóm tắt có thật; TUYỆT ĐỐI không sinh SQL và không được bịa dữ liệu.
 * Khi chưa cấu hình, {@link #available()} = false và hệ thống dùng bộ luật + template tất định.
 */
public interface LlmProvider {

    boolean available();

    Optional<String> complete(String systemPrompt, String userPrompt, int maxTokens);
}
