package rentalhub_be.eval;

import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.test.context.TestPropertySource;
import rentalhub_be.ai.chat.AiChatPlanner;
import rentalhub_be.ai.config.AiSearchProperties;
import rentalhub_be.ai.dto.AiRoomResultDto;
import rentalhub_be.ai.dto.AiRoomSearchRequest;
import rentalhub_be.ai.dto.AiRoomSearchResponse;
import rentalhub_be.ai.embedding.EmbeddingMath;
import rentalhub_be.ai.embedding.LocalHashEmbeddingProvider;
import rentalhub_be.ai.geocoding.GeocodingService;
import rentalhub_be.ai.index.PostSearchDocumentService;
import rentalhub_be.ai.llm.OpenAiCompatibleLlmProvider;
import rentalhub_be.ai.nlu.RuleBasedCriteriaExtractor;
import rentalhub_be.ai.response.ResponseComposer;
import rentalhub_be.ai.search.AiRoomSearchService;
import rentalhub_be.common.constant.HostelStatus;
import rentalhub_be.common.constant.PostStatus;
import rentalhub_be.common.constant.RoomStatus;
import rentalhub_be.entities.Account;
import rentalhub_be.entities.Amenity;
import rentalhub_be.entities.Hostel;
import rentalhub_be.entities.Post;
import rentalhub_be.entities.PostSearchDocument;
import rentalhub_be.entities.Room;
import rentalhub_be.entities.RoomAmenity;
import rentalhub_be.entities.User;
import rentalhub_be.repository.AiSearchConversationRepository;
import rentalhub_be.repository.AiSearchMessageRepository;
import rentalhub_be.repository.AmenityRepository;
import rentalhub_be.repository.PostRepository;
import rentalhub_be.repository.PostSearchDocumentRepository;
import rentalhub_be.repository.ReviewRepository;
import rentalhub_be.repository.RoomAmenityRepository;
import rentalhub_be.repository.RoomImageRepository;
import rentalhub_be.repository.UserRepository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Harness đánh giá AI Room Search (tính năng AI #1).
 *
 * <p>Chạy pipeline THẬT: nạp corpus có kiểm soát vào H2, thực thi
 * {@link AiRoomSearchService#search} (JPA Specification lọc cứng giá/diện tích/tiện ích/địa danh),
 * gọi LLM Groq thật để sinh câu trả lời RAG, rồi xuất question/answer/context/ground_truth ra
 * {@code eval/ai-search/outputs.json} để RAGAS chấm điểm.</p>
 *
 * <p>Chỉ dùng khi được gọi tường minh: {@code mvn test -Dtest=AiSearchEvalIT}. Harness tắt LLM ở
 * khâu trích xuất tiêu chí ({@code criteriaEnabled=false}) để truy xuất tất định, nhưng bật LLM ở
 * khâu sinh câu trả lời ({@code responseEnabled=true}) — đúng phần RAG cần đánh giá.</p>
 */
@DataJpaTest(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.show-sql=false",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:ai_search_eval;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"
})
@TestPropertySource(properties = "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect")
class AiSearchEvalIT {

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private PostRepository postRepository;

    @Autowired
    private PostSearchDocumentRepository postSearchDocumentRepository;

    @Autowired
    private AmenityRepository amenityRepository;

    @Autowired
    private RoomAmenityRepository roomAmenityRepository;

    @Autowired
    private RoomImageRepository roomImageRepository;

    @Autowired
    private ReviewRepository reviewRepository;

    @Autowired
    private AiSearchConversationRepository conversationRepository;

    @Autowired
    private AiSearchMessageRepository messageRepository;

    @Autowired
    private UserRepository userRepository;

    @Test
    void exportsRagOutputs() throws Exception {
        JsonMapper mapper = EvalSupport.mapper();
        Path datasetPath = EvalSupport.repoRoot().resolve("eval").resolve("ai-search").resolve("dataset.json");
        assumeTrue(Files.exists(datasetPath), "Không tìm thấy dataset: " + datasetPath);
        assumeTrue(!EvalSupport.dotenv().getOrDefault("AI_LLM_API_KEY", "").isBlank(),
                "Thiếu AI_LLM_API_KEY trong rentalhub-be/.env");

        EvalSupport.addTimestampDefaults(dataSource);

        JsonNode dataset = mapper.readTree(Files.readString(datasetPath, StandardCharsets.UTF_8));

        LocalHashEmbeddingProvider embeddingProvider = new LocalHashEmbeddingProvider("local-hash-v1", 256);
        PostSearchDocumentService documentService = new PostSearchDocumentService(
                postRepository, postSearchDocumentRepository, amenityRepository,
                roomAmenityRepository, embeddingProvider, mapper);

        Map<String, Long> amenityIdByCode = seedAmenities(dataset.path("amenities"));
        User owner = createUser("eval-owner", "Chủ trọ đánh giá", "owner-eval@example.com");
        User searcher = createUser("eval-searcher", "Người tìm phòng", "searcher-eval@example.com");

        Map<String, Hostel> hostels = seedHostels(dataset.path("hostels"), owner);

        Map<String, Long> postIdByLabel = new LinkedHashMap<>();
        Map<String, List<String>> amenityNamesByLabel = new LinkedHashMap<>();
        seedCorpus(dataset.path("corpus"), hostels, amenityIdByCode, documentService,
                postIdByLabel, amenityNamesByLabel);
        entityManager.flush();

        Map<String, String> env = EvalSupport.dotenv();
        AiSearchProperties properties = new AiSearchProperties(
                "local-hash", 256, "local-hash-v1", "", "", 8000,
                true, false, true,
                env.getOrDefault("AI_LLM_BASE_URL", ""),
                env.getOrDefault("AI_LLM_API_KEY", ""),
                env.getOrDefault("AI_LLM_MODEL", ""),
                60000,
                false, "https://photon.komoot.io/api", 6000, 30, 2, 500,
                300, 6, 24, 50.0, 300_000L, 60_000L);

        OpenAiCompatibleLlmProvider realLlm = new OpenAiCompatibleLlmProvider(true,
                properties.llmBaseUrl(), properties.llmApiKey(), properties.llmModel(), 60000, mapper);
        EvalSupport.RetryingLlm robustLlm = new EvalSupport.RetryingLlm(realLlm, 8, 12000);
        EvalSupport.CapturingLlm capturingLlm = new EvalSupport.CapturingLlm(robustLlm);

        GeocodingService geocoding = mock(GeocodingService.class);
        when(geocoding.resolve(anyString())).thenReturn(Optional.empty());

        RuleBasedCriteriaExtractor extractor = new RuleBasedCriteriaExtractor(geocoding);
        AiChatPlanner planner = new AiChatPlanner(capturingLlm, properties, mapper, extractor);
        ResponseComposer composer = new ResponseComposer(capturingLlm, properties);

        AiRoomSearchService service = new AiRoomSearchService(
                planner, geocoding, embeddingProvider, documentService, composer, properties,
                postRepository, postSearchDocumentRepository, amenityRepository,
                roomAmenityRepository, roomImageRepository, reviewRepository,
                conversationRepository, messageRepository, userRepository, mapper);

        List<Map<String, Object>> results = new ArrayList<>();
        for (JsonNode caseNode : dataset.path("cases")) {
            String id = caseNode.path("id").asText();
            String question = caseNode.path("question").asText();
            capturingLlm.reset();
            AiRoomSearchResponse response = service.search(
                    searcher.getId(), new AiRoomSearchRequest(question, null, 0, 6));

            List<Long> retrievedIds = response.results().stream()
                    .map(AiRoomResultDto::postId).toList();
            List<String> retrievedLabels = new ArrayList<>();
            for (Map.Entry<String, Long> entry : postIdByLabel.entrySet()) {
                if (retrievedIds.contains(entry.getValue())) {
                    retrievedLabels.add(entry.getKey());
                }
            }

            Map<String, Object> record = new LinkedHashMap<>();
            record.put("id", id);
            record.put("question", question);
            record.put("ground_truth", caseNode.path("ground_truth").asText());
            record.put("answer", response.answer());
            record.put("llm_answer", capturingLlm.lastReply());
            record.put("contexts", EvalSupport.extractContexts(capturingLlm.userPrompt()));
            record.put("expected_labels", labels(caseNode.path("expected")));
            record.put("retrieved_labels", retrievedLabels);
            record.put("retrieved_post_ids", retrievedIds);
            record.put("total_elements", response.totalElements());
            record.put("retrieved_documents", response.retrievedDocuments());
            record.put("llm_calls", capturingLlm.calls());
            record.put("criteria", response.criteria());
            results.add(record);

            System.out.printf("[AI-SEARCH-EVAL] %s | q=%s | expected=%s | got=%s | total=%d | llm=%d%n",
                    id, question, labels(caseNode.path("expected")), retrievedLabels,
                    response.totalElements(), capturingLlm.calls());

            Thread.sleep(3000);
        }

        Map<String, Object> output = new LinkedHashMap<>();
        output.put("feature", "AI Room Search (RAG)");
        output.put("generated_at", LocalDateTime.now().toString());
        output.put("model", properties.llmModel());
        output.put("corpus_size", postIdByLabel.size());
        output.put("criteria_source", "rule-based (deterministic)");
        output.put("cases", results);

        Path target = EvalSupport.repoRoot().resolve("eval").resolve("ai-search").resolve("outputs.json");
        EvalSupport.writeJson(target, output, mapper);
        System.out.println("[AI-SEARCH-EVAL] Đã ghi " + target);
    }

    private Map<String, Long> seedAmenities(JsonNode amenities) {
        Map<String, Long> idByCode = new LinkedHashMap<>();
        for (JsonNode node : amenities) {
            Amenity amenity = new Amenity();
            amenity.setId(node.path("id").asLong());
            amenity.setCode(node.path("code").asText());
            amenity.setName(node.path("name").asText());
            amenity.setCategory(node.path("category").asText());
            amenity.setActive(true);
            entityManager.persist(amenity);
            idByCode.put(amenity.getCode(), amenity.getId());
        }
        entityManager.flush();
        return idByCode;
    }

    private User createUser(String username, String fullName, String email) {
        Account account = new Account();
        account.setUsername(username);
        account.setPasswordHash("x");
        account.setRole("RENTER");
        account.setStatus("ACTIVE");
        entityManager.persist(account);

        User user = new User();
        user.setAccount(account);
        user.setFullName(fullName);
        user.setEmail(email);
        entityManager.persist(user);
        return user;
    }

    private Map<String, Hostel> seedHostels(JsonNode hostels, User owner) {
        Map<String, Hostel> byLabel = new LinkedHashMap<>();
        for (JsonNode node : hostels) {
            Hostel hostel = new Hostel();
            hostel.setOwner(owner);
            hostel.setName(node.path("name").asText());
            hostel.setAddress(node.path("address").asText());
            hostel.setWard(node.path("ward").asText());
            hostel.setProvince(node.path("province").asText());
            hostel.setLatitude(BigDecimal.valueOf(node.path("lat").asDouble()));
            hostel.setLongitude(BigDecimal.valueOf(node.path("lng").asDouble()));
            hostel.setStatus(HostelStatus.ACTIVE);
            entityManager.persist(hostel);
            byLabel.put(node.path("label").asText(), hostel);
        }
        entityManager.flush();
        return byLabel;
    }

    private void seedCorpus(JsonNode corpus, Map<String, Hostel> hostels,
            Map<String, Long> amenityIdByCode, PostSearchDocumentService documentService,
            Map<String, Long> postIdByLabel, Map<String, List<String>> amenityNamesByLabel) {
        Map<String, Post> postsByLabel = new LinkedHashMap<>();
        Map<String, List<String>> amenityCodesByLabel = new LinkedHashMap<>();

        for (JsonNode node : corpus) {
            Room room = new Room();
            room.setHostel(hostels.get(node.path("hostel").asText()));
            room.setName(node.path("roomName").asText());
            room.setDescription(node.path("description").asText());
            room.setPrice(BigDecimal.valueOf(node.path("price").asLong()));
            room.setDeposit(BigDecimal.valueOf(node.path("deposit").asLong()));
            room.setArea(BigDecimal.valueOf(node.path("area").asLong()));
            room.setStatus(RoomStatus.AVAILABLE);
            entityManager.persist(room);

            Post post = new Post();
            post.setRoom(room);
            post.setTitle(node.path("title").asText());
            post.setDescription(node.path("description").asText());
            post.setStatus(PostStatus.PUBLISHED);
            entityManager.persist(post);

            String label = node.path("label").asText();
            postsByLabel.put(label, post);
            amenityCodesByLabel.put(label, labels(node.path("amenities")));
        }
        entityManager.flush();

        for (Map.Entry<String, Post> entry : postsByLabel.entrySet()) {
            String label = entry.getKey();
            Post post = entry.getValue();
            postIdByLabel.put(label, post.getId());

            List<String> codes = amenityCodesByLabel.getOrDefault(label, List.of());
            List<String> names = new ArrayList<>();
            for (String code : codes) {
                Long amenityId = amenityIdByCode.get(code);
                if (amenityId == null) {
                    continue;
                }
                RoomAmenity link = new RoomAmenity();
                link.setRoomId(post.getRoom().getId());
                link.setAmenityId(amenityId);
                entityManager.persist(link);
                names.add(amenityName(amenityId));
            }
            amenityNamesByLabel.put(label, names);

            String document = documentService.buildDocument(post, names);
            PostSearchDocument searchDocument = new PostSearchDocument();
            searchDocument.setId(post.getId());
            searchDocument.setRoomId(post.getRoom().getId());
            searchDocument.setContentHash(EvalSupport.sha256Hex(document));
            searchDocument.setDocument(document);
            searchDocument.setEmbeddingModel("local-hash-v1");
            searchDocument.setDimensions(256);
            searchDocument.setEmbedding(EmbeddingMath.encode(
                    new LocalHashEmbeddingProvider("local-hash-v1", 256).embed(document)));
            searchDocument.setSyncStatus(PostSearchDocumentService.STATUS_SYNCED);
            searchDocument.setUpdatedAt(LocalDateTime.now());
            entityManager.persist(searchDocument);
        }
    }

    private String amenityName(Long amenityId) {
        return amenityRepository.findById(amenityId).map(Amenity::getName).orElse("");
    }

    private static List<String> labels(JsonNode array) {
        List<String> values = new ArrayList<>();
        for (JsonNode item : array) {
            values.add(item.asText());
        }
        return values;
    }
}