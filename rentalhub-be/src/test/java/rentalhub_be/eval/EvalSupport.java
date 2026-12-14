package rentalhub_be.eval;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.sql.DataSource;
import rentalhub_be.ai.llm.LlmProvider;
import rentalhub_be.ai.llm.OpenAiCompatibleLlmProvider;
import tools.jackson.databind.json.JsonMapper;

/**
 * Tiện ích dùng chung cho harness đánh giá AI. Không phụ thuộc Spring context: chỉ đọc cấu hình
 * từ {@code rentalhub-be/.env} và dựng LLM provider thật (Groq, tương thích OpenAI).
 */
public final class EvalSupport {

    private EvalSupport() {
    }

    public static JsonMapper mapper() {
        return JsonMapper.builder().build();
    }

    /** Thư mục gốc repo (chứa {@code eval/} và {@code rentalhub-be/}). */
    public static Path repoRoot() {
        Path current = Paths.get("").toAbsolutePath();
        for (int depth = 0; depth < 6 && current != null; depth++) {
            if (Files.exists(current.resolve("eval").resolve("ai-search").resolve("dataset.json"))) {
                return current;
            }
            Path candidate = current.resolve("..").normalize();
            if (current.equals(candidate)) {
                break;
            }
            current = candidate;
        }
        // Dự phòng: Maven chạy test với working directory = module rentalhub-be.
        return Paths.get("..").toAbsolutePath().normalize();
    }

    /** Đọc file .env (KEY=VALUE) thành map; bỏ qua dòng trống và chú thích. */
    public static Map<String, String> dotenv() {
        Map<String, String> values = new LinkedHashMap<>();
        Path env = repoRoot().resolve("rentalhub-be").resolve(".env");
        if (!Files.exists(env)) {
            return values;
        }
        try {
            for (String line : Files.readAllLines(env, StandardCharsets.UTF_8)) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                    continue;
                }
                int eq = trimmed.indexOf('=');
                if (eq <= 0) {
                    continue;
                }
                String key = trimmed.substring(0, eq).trim();
                String value = trimmed.substring(eq + 1).trim();
                if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
                    value = value.substring(1, value.length() - 1);
                }
                values.put(key, value);
            }
        } catch (IOException exception) {
            throw new IllegalStateException("Không đọc được .env", exception);
        }
        return values;
    }

    public static String llmModel() {
        return dotenv().getOrDefault("AI_LLM_MODEL", "openai/gpt-oss-120b");
    }

    /** LLM thật (Groq) cấu hình từ .env; trả provider không khả dụng nếu thiếu khoá. */
    public static LlmProvider realLlm(JsonMapper mapper) {
        Map<String, String> env = dotenv();
        String baseUrl = env.getOrDefault("AI_LLM_BASE_URL", "");
        String apiKey = env.getOrDefault("AI_LLM_API_KEY", "");
        String model = env.getOrDefault("AI_LLM_MODEL", "");
        boolean enabled = Boolean.parseBoolean(env.getOrDefault("AI_LLM_ENABLED", "true"));
        long timeout = 60_000L;
        return new OpenAiCompatibleLlmProvider(enabled, baseUrl, apiKey, model, timeout, mapper);
    }

    /**
     * Bọc LLM để ghi lại prompt thực tế (dùng tái dựng ngữ cảnh RAG đã đưa vào LLM) rồi uỷ thác
     * cho provider thật. Khi tắt LLM, calls = 0 và prompt rỗng.
     */
    public static final class CapturingLlm implements LlmProvider {

        private final LlmProvider delegate;
        private String systemPrompt;
        private String userPrompt;
        private String lastReply;
        private int calls;

        public CapturingLlm(LlmProvider delegate) {
            this.delegate = delegate;
        }

        @Override
        public boolean available() {
            return delegate.available();
        }

        @Override
        public Optional<String> complete(String system, String user, int maxTokens) {
            calls++;
            this.systemPrompt = system;
            this.userPrompt = user;
            Optional<String> result = delegate.complete(system, user, maxTokens);
            this.lastReply = result.orElse(null);
            return result;
        }

        public void reset() {
            systemPrompt = null;
            userPrompt = null;
            lastReply = null;
            calls = 0;
        }

        public String lastReply() {
            return lastReply;
        }

        public String systemPrompt() {
            return systemPrompt;
        }

        public String userPrompt() {
            return userPrompt;
        }

        public int calls() {
            return calls;
        }
    }

    /**
     * Bọc LLM để thử lại khi nhà cung cấp trả về rỗng (thường gặp HTTP 429 do giới hạn token/phút
     * của gói miễn phí Groq). Nghỉ tăng dần giữa các lần thử để nhường cửa sổ rate-limit.
     */
    public static final class RetryingLlm implements LlmProvider {

        private final LlmProvider delegate;
        private final int maxAttempts;
        private final long baseDelayMs;
        private int retries;

        public RetryingLlm(LlmProvider delegate, int maxAttempts, long baseDelayMs) {
            this.delegate = delegate;
            this.maxAttempts = maxAttempts;
            this.baseDelayMs = baseDelayMs;
        }

        @Override
        public boolean available() {
            return delegate.available();
        }

        @Override
        public Optional<String> complete(String system, String user, int maxTokens) {
            for (int attempt = 1; attempt <= maxAttempts; attempt++) {
                Optional<String> result = delegate.complete(system, user, maxTokens);
                if (result.isPresent() && !result.get().isBlank()) {
                    return result;
                }
                if (attempt < maxAttempts) {
                    retries++;
                    sleep(baseDelayMs * attempt);
                }
            }
            return Optional.empty();
        }

        public int retries() {
            return retries;
        }

        private void sleep(long millis) {
            try {
                Thread.sleep(millis);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
        }
    }

    /**
     * Tái dựng danh sách "Retrieved Documents" (context) từ prompt RAG thực tế đã gửi LLM.
     * Trả danh sách rỗng khi câu trả lời không có tài liệu (trường hợp không tìm thấy phòng).
     */
    public static List<String> extractContexts(String userPrompt) {
        if (userPrompt == null) {
            return List.of();
        }
        String startMarker = "TÀI LIỆU TRUY XUẤT TỪ CƠ SỞ DỮ LIỆU (nguồn sự thật duy nhất):";
        String endMarker = "\n\nTÓM TẮT SỐ LIỆU ĐÃ XÁC MINH:";
        int start = userPrompt.indexOf(startMarker);
        if (start < 0) {
            return List.of();
        }
        start += startMarker.length();
        int end = userPrompt.indexOf(endMarker, start);
        String block = (end < 0 ? userPrompt.substring(start) : userPrompt.substring(start, end)).trim();
        if (block.isEmpty()) {
            return List.of();
        }
        String[] parts = block.split("\\n\\n(?=Tài liệu \\d+:)");
        return java.util.Arrays.stream(parts).map(String::trim).filter(part -> !part.isEmpty()).toList();
    }

    /**
     * H2 không tự thêm DEFAULT cho các cột {@code @Generated(INSERT)} khi Hibernate dựng schema
     * (khác MySQL migration). Bổ sung default để insert được trong harness.
     */
    public static void addTimestampDefaults(DataSource dataSource) {
        String[] tables = {
            "accounts", "users", "hostels", "rooms", "posts", "roomimages",
            "aisearchconversations", "aisearchmessages", "reviews"
        };
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            for (String table : tables) {
                statement.execute("ALTER TABLE " + table
                        + " ALTER COLUMN createdat SET DEFAULT CURRENT_TIMESTAMP");
            }
            statement.execute("ALTER TABLE aisearchconversations"
                    + " ALTER COLUMN updatedat SET DEFAULT CURRENT_TIMESTAMP");
        } catch (Exception exception) {
            throw new IllegalStateException("Không thêm được default timestamp cho H2", exception);
        }
    }

    public static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder(hash.length * 2);
            for (byte item : hash) {
                builder.append(Character.forDigit((item >> 4) & 0xF, 16));
                builder.append(Character.forDigit(item & 0xF, 16));
            }
            return builder.toString();
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    public static void writeJson(Path path, Object value, JsonMapper mapper) {
        try {
            Files.createDirectories(path.getParent());
            String json = mapper.writerWithDefaultPrettyPrinter().writeValueAsString(value);
            Files.writeString(path, json, StandardCharsets.UTF_8);
        } catch (Exception exception) {
            throw new IllegalStateException("Không ghi được " + path, exception);
        }
    }
}