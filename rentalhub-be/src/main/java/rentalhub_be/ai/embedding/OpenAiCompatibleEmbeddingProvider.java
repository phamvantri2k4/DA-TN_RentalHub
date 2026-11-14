package rentalhub_be.ai.embedding;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Provider embedding gọi API tương thích OpenAI ({@code POST {baseUrl}/embeddings}).
 * Chỉ kích hoạt khi cấu hình provider=openai + base-url + API key; timeout rõ ràng; không log khoá.
 */
public class OpenAiCompatibleEmbeddingProvider implements EmbeddingProvider {

    private static final Logger logger = LoggerFactory.getLogger(OpenAiCompatibleEmbeddingProvider.class);

    private final String model;
    private final String modelIdentity;
    private final int dimensions;
    private final String baseUrl;
    private final String apiKey;
    private final JsonMapper jsonMapper;
    private final RestClient restClient;

    public OpenAiCompatibleEmbeddingProvider(
            String model,
            int dimensions,
            String baseUrl,
            String apiKey,
            long timeoutMs,
            JsonMapper jsonMapper) {
        this.model = model;
        this.modelIdentity = "openai-compatible-v2:" + model + ":" + dimensions;
        this.dimensions = dimensions;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.apiKey = apiKey;
        this.jsonMapper = jsonMapper;

        Duration timeout = Duration.ofMillis(timeoutMs);
        var requestFactory = new org.springframework.http.client.JdkClientHttpRequestFactory(
                java.net.http.HttpClient.newBuilder().connectTimeout(timeout).build());
        requestFactory.setReadTimeout(timeout);
        this.restClient = RestClient.builder().requestFactory(requestFactory).build();
    }

    @Override
    public String model() {
        return modelIdentity;
    }

    @Override
    public int dimensions() {
        return dimensions;
    }

    @Override
    public double[] embed(String text) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("model", model);
        payload.put("input", text == null ? "" : text);
        payload.put("dimensions", dimensions);

        String body = restClient.post()
                .uri(baseUrl + "/embeddings")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(jsonMapper.writeValueAsString(payload))
                .retrieve()
                .body(String.class);

        if (body == null || body.isBlank()) {
            throw new IllegalStateException("Embedding API trả về rỗng");
        }

        JsonNode root = jsonMapper.readTree(body);
        JsonNode embedding = root.path("data").path(0).path("embedding");
        if (!embedding.isArray() || embedding.isEmpty()) {
            logger.warn("[AI-Embedding] Phản hồi không có vector hợp lệ");
            throw new IllegalStateException("Embedding API trả về vector không hợp lệ");
        }

        List<Double> values = new ArrayList<>(embedding.size());
        for (JsonNode value : embedding) {
            values.add(value.asDouble());
        }
        double[] vector = EmbeddingMath.toArray(values);
        if (vector.length != dimensions) {
            throw new IllegalStateException("Embedding API trả vector sai số chiều đã cấu hình");
        }
        EmbeddingMath.l2Normalize(vector);
        return vector;
    }
}
