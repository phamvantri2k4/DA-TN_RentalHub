package rentalhub_be.ai.llm;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Client LLM tương thích OpenAI ({@code POST {baseUrl}/chat/completions}) — chỉ dùng khi được bật.
 * Có timeout; lỗi được nuốt và trả {@link Optional#empty()} để hệ thống rơi về template tất định.
 */
public class OpenAiCompatibleLlmProvider implements LlmProvider {

    private static final Logger logger = LoggerFactory.getLogger(OpenAiCompatibleLlmProvider.class);

    private final boolean enabled;
    private final String baseUrl;
    private final String apiKey;
    private final String model;
    private final JsonMapper jsonMapper;
    private final RestClient restClient;

    public OpenAiCompatibleLlmProvider(
            boolean enabled,
            String baseUrl,
            String apiKey,
            String model,
            long timeoutMs,
            JsonMapper jsonMapper) {
        this.enabled = enabled && baseUrl != null && !baseUrl.isBlank()
                && apiKey != null && !apiKey.isBlank()
                && model != null && !model.isBlank();
        this.baseUrl = baseUrl == null ? "" : (baseUrl.endsWith("/")
                ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl);
        this.apiKey = apiKey;
        this.model = model;
        this.jsonMapper = jsonMapper;

        Duration timeout = Duration.ofMillis(timeoutMs);
        var requestFactory = new org.springframework.http.client.JdkClientHttpRequestFactory(
                java.net.http.HttpClient.newBuilder().connectTimeout(timeout).build());
        requestFactory.setReadTimeout(timeout);
        this.restClient = RestClient.builder().requestFactory(requestFactory).build();
    }

    @Override
    public boolean available() {
        return enabled;
    }

    @Override
    public Optional<String> complete(String systemPrompt, String userPrompt, int maxTokens) {
        if (!enabled) {
            return Optional.empty();
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("model", model);
        payload.put("messages", List.of(
                Map.of("role", "system", "content", systemPrompt),
                Map.of("role", "user", "content", userPrompt)));
        payload.put("max_tokens", maxTokens);
        payload.put("temperature", 0.2);

        try {
            String body = restClient.post()
                    .uri(baseUrl + "/chat/completions")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(jsonMapper.writeValueAsString(payload))
                    .retrieve()
                    .body(String.class);

            if (body == null || body.isBlank()) {
                return Optional.empty();
            }
            JsonNode root = jsonMapper.readTree(body);
            String content = root.path("choices").path(0).path("message").path("content").asString(null);
            if (content == null || content.isBlank()) {
                return Optional.empty();
            }
            return Optional.of(content.trim());
        } catch (Exception exception) {
            logger.warn("[AI-LLM] Gọi LLM thất bại: {}", exception.getMessage());
            return Optional.empty();
        }
    }
}
