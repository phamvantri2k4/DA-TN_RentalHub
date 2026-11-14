package rentalhub_be.ai.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Cấu hình cho AI Natural Language Room Search. Tất cả khoá bí mật chỉ đọc từ biến môi trường
 * và không bao giờ được ghi log. Embedding mặc định chạy cục bộ; LLM chỉ hoạt động khi đã cấu hình
 * đầy đủ endpoint, model và API key, nếu thiếu hệ thống tiếp tục dùng bộ luật và template.
 */
@Component
public class AiSearchProperties {

    private final String embeddingProvider;
    private final int embeddingDimensions;
    private final String embeddingModel;
    private final String embeddingBaseUrl;
    private final String embeddingApiKey;
    private final long embeddingTimeoutMs;

    private final boolean llmEnabled;
    private final boolean llmCriteriaEnabled;
    private final boolean llmResponseEnabled;
    private final String llmBaseUrl;
    private final String llmApiKey;
    private final String llmModel;
    private final long llmTimeoutMs;

    private final boolean geocodingExternalEnabled;
    private final String geocodingBaseUrl;
    private final long geocodingTimeoutMs;
    private final int geocodingCacheTtlDays;
    private final int geocodingMaxRetries;
    private final long geocodingRetryBackoffMs;

    private final int maxCandidates;
    private final int defaultPageSize;
    private final int maxPageSize;
    private final double maxRadiusKm;
    private final long retryIntervalMs;
    private final long retryInitialDelayMs;

    public AiSearchProperties(
            @Value("${ai.embedding.provider:local-hash}") String embeddingProvider,
            @Value("${ai.embedding.dimensions:256}") int embeddingDimensions,
            @Value("${ai.embedding.model:}") String embeddingModel,
            @Value("${ai.embedding.base-url:}") String embeddingBaseUrl,
            @Value("${AI_EMBEDDING_API_KEY:}") String embeddingApiKey,
            @Value("${ai.embedding.timeout-ms:8000}") long embeddingTimeoutMs,
            @Value("${ai.llm.enabled:true}") boolean llmEnabled,
            @Value("${ai.llm.criteria-enabled:true}") boolean llmCriteriaEnabled,
            @Value("${ai.llm.response-enabled:true}") boolean llmResponseEnabled,
            @Value("${ai.llm.base-url:}") String llmBaseUrl,
            @Value("${AI_LLM_API_KEY:}") String llmApiKey,
            @Value("${ai.llm.model:}") String llmModel,
            @Value("${ai.llm.timeout-ms:12000}") long llmTimeoutMs,
            @Value("${ai.geocoding.external-enabled:false}") boolean geocodingExternalEnabled,
            @Value("${ai.geocoding.base-url:https://photon.komoot.io/api}") String geocodingBaseUrl,
            @Value("${ai.geocoding.timeout-ms:6000}") long geocodingTimeoutMs,
            @Value("${ai.geocoding.cache-ttl-days:30}") int geocodingCacheTtlDays,
            @Value("${ai.geocoding.max-retries:2}") int geocodingMaxRetries,
            @Value("${ai.geocoding.retry-backoff-ms:500}") long geocodingRetryBackoffMs,
            @Value("${ai.search.max-candidates:300}") int maxCandidates,
            @Value("${ai.search.default-page-size:6}") int defaultPageSize,
            @Value("${ai.search.max-page-size:24}") int maxPageSize,
            @Value("${ai.search.max-radius-km:50}") double maxRadiusKm,
            @Value("${ai.search.retry-interval-ms:300000}") long retryIntervalMs,
            @Value("${ai.search.retry-initial-delay-ms:60000}") long retryInitialDelayMs) {
        this.embeddingProvider = embeddingProvider;
        this.embeddingDimensions = embeddingDimensions;
        this.embeddingModel = embeddingModel;
        this.embeddingBaseUrl = embeddingBaseUrl;
        this.embeddingApiKey = embeddingApiKey;
        this.embeddingTimeoutMs = embeddingTimeoutMs;
        this.llmEnabled = llmEnabled;
        this.llmCriteriaEnabled = llmCriteriaEnabled;
        this.llmResponseEnabled = llmResponseEnabled;
        this.llmBaseUrl = llmBaseUrl;
        this.llmApiKey = llmApiKey;
        this.llmModel = llmModel;
        this.llmTimeoutMs = llmTimeoutMs;
        this.geocodingExternalEnabled = geocodingExternalEnabled;
        this.geocodingBaseUrl = geocodingBaseUrl;
        this.geocodingTimeoutMs = geocodingTimeoutMs;
        this.geocodingCacheTtlDays = geocodingCacheTtlDays;
        this.geocodingMaxRetries = geocodingMaxRetries;
        this.geocodingRetryBackoffMs = geocodingRetryBackoffMs;
        this.maxCandidates = maxCandidates;
        this.defaultPageSize = defaultPageSize;
        this.maxPageSize = maxPageSize;
        this.maxRadiusKm = maxRadiusKm;
        this.retryIntervalMs = retryIntervalMs;
        this.retryInitialDelayMs = retryInitialDelayMs;
    }

    public String embeddingProvider() {
        return embeddingProvider;
    }

    public int embeddingDimensions() {
        return embeddingDimensions;
    }

    public String embeddingModel() {
        return embeddingModel;
    }

    public String embeddingBaseUrl() {
        return embeddingBaseUrl;
    }

    public String embeddingApiKey() {
        return embeddingApiKey;
    }

    public long embeddingTimeoutMs() {
        return embeddingTimeoutMs;
    }

    public boolean llmEnabled() {
        return llmEnabled;
    }

    public boolean llmCriteriaEnabled() {
        return llmEnabled && llmCriteriaEnabled;
    }

    public boolean llmResponseEnabled() {
        return llmEnabled && llmResponseEnabled;
    }

    public String llmBaseUrl() {
        return llmBaseUrl;
    }

    public String llmApiKey() {
        return llmApiKey;
    }

    public String llmModel() {
        return llmModel;
    }

    public long llmTimeoutMs() {
        return llmTimeoutMs;
    }

    public boolean geocodingExternalEnabled() {
        return geocodingExternalEnabled;
    }

    public String geocodingBaseUrl() {
        return geocodingBaseUrl;
    }

    public long geocodingTimeoutMs() {
        return geocodingTimeoutMs;
    }

    public int geocodingCacheTtlDays() {
        return geocodingCacheTtlDays;
    }

    public int geocodingMaxRetries() {
        return geocodingMaxRetries;
    }

    public long geocodingRetryBackoffMs() {
        return geocodingRetryBackoffMs;
    }

    public int maxCandidates() {
        return maxCandidates;
    }

    public int defaultPageSize() {
        return defaultPageSize;
    }

    public int maxPageSize() {
        return maxPageSize;
    }

    public double maxRadiusKm() {
        return maxRadiusKm;
    }

    public long retryIntervalMs() {
        return retryIntervalMs;
    }

    public long retryInitialDelayMs() {
        return retryInitialDelayMs;
    }

    /** Bật LLM khi có đủ cấu hình (base-url + model + key) và cờ enabled. */
    public boolean llmConfigured() {
        return llmEnabled
                && llmBaseUrl != null && !llmBaseUrl.isBlank()
                && llmModel != null && !llmModel.isBlank()
                && llmApiKey != null && !llmApiKey.isBlank();
    }

    /** Bật embedding qua API ngoài khi provider là openai và có đủ cấu hình. */
    public boolean externalEmbeddingConfigured() {
        return "openai".equalsIgnoreCase(embeddingProvider)
                && embeddingModel != null && !embeddingModel.isBlank()
                && embeddingDimensions > 0
                && embeddingBaseUrl != null && !embeddingBaseUrl.isBlank()
                && embeddingApiKey != null && !embeddingApiKey.isBlank();
    }
}
