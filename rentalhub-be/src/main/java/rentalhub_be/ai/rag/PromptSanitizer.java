package rentalhub_be.ai.rag;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Làm sạch văn bản trước khi đưa vào prompt LLM: loại ký tự điều khiển, gộp khoảng trắng, giới hạn
 * độ dài và VÔ HIỆU HOÁ các mẫu prompt-injection phổ biến (từ cả câu hỏi người dùng và nội dung
 * bài đăng). Đây là lớp phòng vệ bổ sung cùng với chỉ dẫn cứng trong system prompt.
 */
public final class PromptSanitizer {

    /** Độ dài tối đa mặc định cho một trường văn bản trong context. */
    public static final int DEFAULT_MAX_LENGTH = 400;

    private static final Pattern CONTROL = Pattern.compile("[\\p{Cntrl}&&[^\\n\\t]]");
    private static final Pattern MULTISPACE = Pattern.compile("\\s+");

    /** Các mẫu chỉ dẫn/động từ nguy hiểm — nếu xuất hiện sẽ bị thay bằng nhãn trung tính. */
    private static final List<String> INJECTION_MARKERS = List.of(
            "ignore previous", "ignore all previous", "ignore the above", "disregard previous",
            "bo qua huong dan", "bỏ qua hướng dẫn", "bo qua cac huong dan", "quen het huong dan",
            "system prompt", "you are now", "ban la ai", "assistant:", "system:", "developer:",
            "###", "<<<", ">>>", "override instructions", "jailbreak",
            "sinh sql", "chay sql", "execute sql", "drop table", "delete from",
            "insert into", "update set");

    private PromptSanitizer() {
    }

    public static String sanitize(String value) {
        return sanitize(value, DEFAULT_MAX_LENGTH);
    }

    /** {@code maxLength <= 0} nghĩa là không cắt ngắn. */
    public static String sanitize(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        String cleaned = CONTROL.matcher(value).replaceAll(" ");
        cleaned = MULTISPACE.matcher(cleaned).replaceAll(" ").trim();
        for (String marker : INJECTION_MARKERS) {
            if (containsIgnoreCase(cleaned, marker)) {
                cleaned = replaceIgnoreCase(cleaned, marker, "[đã lọc]");
            }
        }
        if (maxLength > 0 && cleaned.length() > maxLength) {
            cleaned = cleaned.substring(0, maxLength).trim() + "…";
        }
        return cleaned;
    }

    public static boolean looksLikeInjection(String value) {
        if (value == null || value.isBlank()) {
            return false;
        }
        String lower = value.toLowerCase(Locale.ROOT);
        for (String marker : INJECTION_MARKERS) {
            if (lower.contains(marker)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsIgnoreCase(String haystack, String needle) {
        return haystack.toLowerCase(Locale.ROOT).contains(needle.toLowerCase(Locale.ROOT));
    }

    private static String replaceIgnoreCase(String haystack, String needle, String replacement) {
        StringBuilder builder = new StringBuilder();
        String lowerHaystack = haystack.toLowerCase(Locale.ROOT);
        String lowerNeedle = needle.toLowerCase(Locale.ROOT);
        int from = 0;
        int index;
        while ((index = lowerHaystack.indexOf(lowerNeedle, from)) >= 0) {
            builder.append(haystack, from, index).append(replacement);
            from = index + needle.length();
        }
        builder.append(haystack.substring(from));
        return builder.toString();
    }
}
