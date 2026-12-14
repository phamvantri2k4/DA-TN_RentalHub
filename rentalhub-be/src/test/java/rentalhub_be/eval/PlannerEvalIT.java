package rentalhub_be.eval;

import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import rentalhub_be.ai.chat.AiChatPlanner;
import rentalhub_be.ai.chat.ChatPlan;
import rentalhub_be.ai.config.AiSearchProperties;
import rentalhub_be.ai.geocoding.GeocodingService;
import rentalhub_be.ai.llm.OpenAiCompatibleLlmProvider;
import rentalhub_be.ai.model.SearchCriteria;
import rentalhub_be.ai.nlu.RuleBasedCriteriaExtractor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Harness đánh giá AI Chat Planner (tính năng AI #2).
 *
 * <p>Không cần cơ sở dữ liệu: gọi thẳng {@link AiChatPlanner#plan} với LLM Groq thật và bộ luật
 * dự phòng, rồi xuất intent + tiêu chí trích được ra {@code eval/planner/outputs.json}. Chỉ chạy
 * khi được gọi tường minh: {@code mvn test -Dtest=PlannerEvalIT}.</p>
 */
class PlannerEvalIT {

    private static final Set<String> AMENITY_CODES = Set.of(
            "AIR_CONDITIONER", "PRIVATE_BATHROOM", "COOKING_ALLOWED", "PARKING",
            "MEZZANINE", "BALCONY", "FURNISHED");

    @Test
    void exportsPlannerOutputs() throws Exception {
        JsonMapper mapper = EvalSupport.mapper();
        Path datasetPath = EvalSupport.repoRoot().resolve("eval").resolve("planner").resolve("dataset.json");
        assumeTrue(Files.exists(datasetPath), "Không tìm thấy dataset: " + datasetPath);
        assumeTrue(!EvalSupport.dotenv().getOrDefault("AI_LLM_API_KEY", "").isBlank(),
                "Thiếu AI_LLM_API_KEY trong rentalhub-be/.env");

        Map<String, String> env = EvalSupport.dotenv();
        AiSearchProperties properties = new AiSearchProperties(
                "local-hash", 256, "local-hash-v1", "", "", 8000,
                true, true, true,
                env.getOrDefault("AI_LLM_BASE_URL", ""),
                env.getOrDefault("AI_LLM_API_KEY", ""),
                env.getOrDefault("AI_LLM_MODEL", ""),
                60000,
                false, "https://photon.komoot.io/api", 6000, 30, 2, 500,
                300, 6, 24, 50.0, 300_000L, 60_000L);

        OpenAiCompatibleLlmProvider realLlm = new OpenAiCompatibleLlmProvider(true,
                properties.llmBaseUrl(), properties.llmApiKey(), properties.llmModel(), 60000, mapper);
        EvalSupport.RetryingLlm robustLlm = new EvalSupport.RetryingLlm(realLlm, 8, 12000);

        GeocodingService geocoding = mock(GeocodingService.class);
        when(geocoding.resolve(anyString())).thenReturn(Optional.empty());
        RuleBasedCriteriaExtractor extractor = new RuleBasedCriteriaExtractor(geocoding);
        AiChatPlanner planner = new AiChatPlanner(robustLlm, properties, mapper, extractor);

        JsonNode dataset = mapper.readTree(Files.readString(datasetPath, StandardCharsets.UTF_8));

        List<Map<String, Object>> results = new ArrayList<>();
        for (JsonNode caseNode : dataset.path("cases")) {
            String id = caseNode.path("id").asText();
            String message = caseNode.path("message").asText();
            SearchCriteria prior = buildPrior(caseNode.path("prior"));

            long started = System.currentTimeMillis();
            ChatPlan plan = planner.plan(message, prior, List.of(), AMENITY_CODES);
            long elapsed = System.currentTimeMillis() - started;

            JsonNode expected = caseNode.path("expected");
            Map<String, Object> record = new LinkedHashMap<>();
            record.put("id", id);
            record.put("message", message);
            record.put("prior", priorSnapshot(prior));
            record.put("expected", toMap(expected));
            record.put("actual", planSnapshot(plan));
            record.put("elapsed_ms", elapsed);
            results.add(record);

            System.out.printf("[PLANNER-EVAL] %s | msg=%s | intent=%s (exp %s) | loc=%s | maxP=%s | amen=%s%n",
                    id, message, plan.intent(), expected.path("intent").asText(),
                    plan.location(), plan.maxPrice(), plan.amenities());

            // Nhịp nghỉ để giảm va chạm giới hạn token/phút của gói miễn phí Groq.
            Thread.sleep(4000);
        }

        Map<String, Object> output = new LinkedHashMap<>();
        output.put("feature", "AI Chat Planner (intent + criteria extraction)");
        output.put("generated_at", LocalDateTime.now().toString());
        output.put("model", properties.llmModel());
        output.put("amenity_codes", AMENITY_CODES);
        output.put("cases", results);

        Path target = EvalSupport.repoRoot().resolve("eval").resolve("planner").resolve("outputs.json");
        EvalSupport.writeJson(target, output, mapper);
        System.out.println("[PLANNER-EVAL] Đã ghi " + target);
    }

    private SearchCriteria buildPrior(JsonNode priorNode) {
        if (priorNode == null || priorNode.isMissingNode() || !priorNode.isObject()) {
            return null;
        }
        SearchCriteria prior = new SearchCriteria();
        String location = text(priorNode.path("location"));
        if (location != null) {
            prior.locationText(location);
            prior.locationRequested(true);
        }
        if (priorNode.hasNonNull("min_price")) {
            prior.minPrice(BigDecimal.valueOf(priorNode.path("min_price").asLong()));
        }
        if (priorNode.hasNonNull("max_price")) {
            prior.maxPrice(BigDecimal.valueOf(priorNode.path("max_price").asLong()));
        }
        if (priorNode.hasNonNull("min_area")) {
            prior.minArea(BigDecimal.valueOf(priorNode.path("min_area").asLong()));
        }
        if (priorNode.hasNonNull("max_area")) {
            prior.maxArea(BigDecimal.valueOf(priorNode.path("max_area").asLong()));
        }
        for (JsonNode amenity : priorNode.path("amenities")) {
            prior.addAmenity(amenity.asText());
        }
        return prior;
    }

    private Map<String, Object> priorSnapshot(SearchCriteria prior) {
        if (prior == null) {
            return null;
        }
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("location", prior.locationText());
        snapshot.put("min_price", prior.minPrice());
        snapshot.put("max_price", prior.maxPrice());
        snapshot.put("min_area", prior.minArea());
        snapshot.put("max_area", prior.maxArea());
        snapshot.put("amenities", new LinkedHashSet<>(prior.amenities()));
        snapshot.put("sort", prior.sort());
        return snapshot;
    }

    private Map<String, Object> planSnapshot(ChatPlan plan) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("intent", plan.intent().name());
        snapshot.put("in_scope", plan.inScope());
        snapshot.put("rewritten_query", plan.rewrittenQuery());
        snapshot.put("location", plan.location());
        snapshot.put("keyword", plan.keyword());
        snapshot.put("min_price", plan.minPrice());
        snapshot.put("max_price", plan.maxPrice());
        snapshot.put("min_area", plan.minArea());
        snapshot.put("max_area", plan.maxArea());
        snapshot.put("amenities", plan.amenities());
        snapshot.put("sort", plan.sort());
        snapshot.put("direct_reply", plan.directReply());
        return snapshot;
    }

    private Map<String, Object> toMap(JsonNode node) {
        Map<String, Object> map = new LinkedHashMap<>();
        if (node.hasNonNull("intent")) {
            map.put("intent", node.path("intent").asText());
        }
        map.put("in_scope", node.path("in_scope").asBoolean());
        map.put("location", text(node.path("location")));
        map.put("min_price", node.hasNonNull("min_price") ? node.path("min_price").asLong() : null);
        map.put("max_price", node.hasNonNull("max_price") ? node.path("max_price").asLong() : null);
        map.put("min_area", node.hasNonNull("min_area") ? node.path("min_area").asLong() : null);
        map.put("max_area", node.hasNonNull("max_area") ? node.path("max_area").asLong() : null);
        List<String> amenities = new ArrayList<>();
        for (JsonNode amenity : node.path("amenities")) {
            amenities.add(amenity.asText());
        }
        map.put("amenities", amenities);
        map.put("sort", text(node.path("sort")));
        return map;
    }

    private String text(JsonNode node) {
        if (node == null || node.isNull() || node.isMissingNode()) {
            return null;
        }
        String value = node.asText("").trim();
        return value.isBlank() ? null : value;
    }
}
