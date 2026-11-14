package rentalhub_be.ai.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import rentalhub_be.ai.embedding.EmbeddingProvider;
import rentalhub_be.ai.embedding.LocalHashEmbeddingProvider;
import rentalhub_be.ai.embedding.OpenAiCompatibleEmbeddingProvider;
import rentalhub_be.ai.llm.LlmProvider;
import rentalhub_be.ai.llm.OpenAiCompatibleLlmProvider;
import tools.jackson.databind.json.JsonMapper;

/** Chọn nhà cung cấp embedding/LLM theo cấu hình (mặc định: cục bộ, tất định, không cần mạng). */
@Configuration
public class AiSearchConfig {

    @Bean
    public EmbeddingProvider embeddingProvider(AiSearchProperties properties, JsonMapper jsonMapper) {
        if ("openai".equalsIgnoreCase(properties.embeddingProvider())) {
            if (!properties.externalEmbeddingConfigured()) {
                throw new IllegalStateException(
                        "AI_EMBEDDING_PROVIDER=openai requires AI_EMBEDDING_MODEL, positive AI_EMBEDDING_DIMENSIONS, "
                                + "AI_EMBEDDING_BASE_URL, and AI_EMBEDDING_API_KEY");
            }
            return new OpenAiCompatibleEmbeddingProvider(
                    properties.embeddingModel(),
                    properties.embeddingDimensions(),
                    properties.embeddingBaseUrl(),
                    properties.embeddingApiKey(),
                    properties.embeddingTimeoutMs(),
                    jsonMapper);
        }
        if (!"local-hash".equalsIgnoreCase(properties.embeddingProvider())) {
            throw new IllegalStateException(
                    "Unsupported AI_EMBEDDING_PROVIDER: " + properties.embeddingProvider());
        }
        return new LocalHashEmbeddingProvider("local-hash-v1", properties.embeddingDimensions());
    }

    @Bean
    public LlmProvider llmProvider(AiSearchProperties properties, JsonMapper jsonMapper) {
        return new OpenAiCompatibleLlmProvider(
                properties.llmConfigured(),
                properties.llmBaseUrl(),
                properties.llmApiKey(),
                properties.llmModel(),
                properties.llmTimeoutMs(),
                jsonMapper);
    }
}
