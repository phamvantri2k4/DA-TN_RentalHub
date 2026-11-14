package rentalhub_be.ai.search;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rentalhub_be.ai.config.AiSearchProperties;
import rentalhub_be.ai.dto.AiRoomResultDto;
import rentalhub_be.ai.dto.AiRoomSearchRequest;
import rentalhub_be.ai.dto.AiRoomSearchResponse;
import rentalhub_be.ai.dto.AiSearchConversationHistory;
import rentalhub_be.ai.dto.AiSearchConversationSummary;
import rentalhub_be.ai.dto.AiSearchCriteriaDto;
import rentalhub_be.ai.dto.AiSearchMessageResponse;
import rentalhub_be.ai.dto.AiSearchOptionsResponse;
import rentalhub_be.ai.embedding.EmbeddingMath;
import rentalhub_be.ai.embedding.EmbeddingProvider;
import rentalhub_be.ai.chat.AiChatPlanner;
import rentalhub_be.ai.chat.ChatIntent;
import rentalhub_be.ai.chat.ChatPlan;
import rentalhub_be.ai.geocoding.GeocodingService;
import rentalhub_be.ai.index.PostSearchDocumentService;
import rentalhub_be.ai.model.GeoPoint;
import rentalhub_be.ai.model.SearchCriteria;
import rentalhub_be.ai.nlu.VietnameseConceptDictionary;
import rentalhub_be.ai.nlu.VietnameseTextNormalizer;
import rentalhub_be.ai.rag.HybridRetriever;
import rentalhub_be.ai.rag.RagContext;
import rentalhub_be.ai.rag.RagContextBuilder;
import rentalhub_be.ai.rag.RagDocument;
import rentalhub_be.ai.rag.Reranker;
import rentalhub_be.ai.rag.VectorRetriever;
import rentalhub_be.ai.response.ResponseComposer;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.entities.AiSearchConversation;
import rentalhub_be.entities.AiSearchMessage;
import rentalhub_be.entities.Amenity;
import rentalhub_be.entities.Hostel;
import rentalhub_be.entities.Post;
import rentalhub_be.entities.PostSearchDocument;
import rentalhub_be.entities.Room;
import rentalhub_be.entities.RoomAmenity;
import rentalhub_be.entities.RoomImage;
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
import tools.jackson.databind.json.JsonMapper;

/**
 * Bộ máy tìm phòng bằng ngôn ngữ tự nhiên: trích tiêu chí → lọc cứng trên MySQL → xếp hạng lai
 * (semantic + khoảng cách + giá + tiện ích + độ đầy đủ + độ mới) → sinh phản hồi.
 *
 * <p>Nguyên tắc bất biến: MySQL là nguồn sự thật; kết quả trả về LUÔN được đọc lại từ bảng chính
 * (Posts/Rooms/Hostels), không có phòng/giá/địa chỉ nào do LLM tạo ra. LLM (nếu bật) chỉ diễn đạt
 * lại phần tóm tắt có thật. Từ khoá chỉ là tín hiệu xếp hạng mềm, không phải bộ lọc cứng.</p>
 */
@Service
public class AiRoomSearchService {

    private static final Logger logger = LoggerFactory.getLogger(AiRoomSearchService.class);

    private static final int MAX_MESSAGE_LENGTH = 1000;
    private static final String ROLE_USER = "USER";
    private static final String ROLE_ASSISTANT = "ASSISTANT";

    /** Điểm cộng cho phòng nằm trong hộp bao địa danh đã xác minh. */
    private static final double LOCATION_BOX_INSIDE_BONUS = 15.0;
    /** Điểm trừ cho phòng nằm ngoài hộp bao địa danh (gợi ý mở rộng). */
    private static final double LOCATION_BOX_OUTSIDE_PENALTY = 25.0;

    /** Vai trò của hộp bao địa danh trong truy vấn hiện tại: lọc cứng hay chỉ xếp hạng. */
    private enum LocationBoxRole {
        NONE, FILTER, RANKING
    }

    private static final String SORT_RELEVANCE = "RELEVANCE";
    private static final String SORT_PRICE_ASC = "PRICE_ASC";
    private static final String SORT_PRICE_DESC = "PRICE_DESC";
    private static final String SORT_AREA_ASC = "AREA_ASC";
    private static final String SORT_AREA_DESC = "AREA_DESC";
    private static final String SORT_NEWEST = "NEWEST";
    private static final String SORT_NEAREST = "NEAREST";

    private final AiChatPlanner chatPlanner;
    private final GeocodingService geocodingService;
    private final EmbeddingProvider embeddingProvider;
    private final PostSearchDocumentService postSearchDocumentService;
    private final ResponseComposer responseComposer;
    private final AiSearchProperties properties;
    private final PostRepository postRepository;
    private final PostSearchDocumentRepository postSearchDocumentRepository;
    private final AmenityRepository amenityRepository;
    private final RoomAmenityRepository roomAmenityRepository;
    private final RoomImageRepository roomImageRepository;
    private final ReviewRepository reviewRepository;
    private final AiSearchConversationRepository conversationRepository;
    private final AiSearchMessageRepository messageRepository;
    private final UserRepository userRepository;
    private final JsonMapper jsonMapper;

    /**
     * Truy xuất lai và reranker được dựng từ chính các repository đã tiêm — không cần bean Spring
     * riêng vì chúng là logic thuần, dễ kiểm thử độc lập.
     */
    private final VectorRetriever vectorRetriever;
    private final HybridRetriever hybridRetriever;

    public AiRoomSearchService(
            AiChatPlanner chatPlanner,
            GeocodingService geocodingService,
            EmbeddingProvider embeddingProvider,
            PostSearchDocumentService postSearchDocumentService,
            ResponseComposer responseComposer,
            AiSearchProperties properties,
            PostRepository postRepository,
            PostSearchDocumentRepository postSearchDocumentRepository,
            AmenityRepository amenityRepository,
            RoomAmenityRepository roomAmenityRepository,
            RoomImageRepository roomImageRepository,
            ReviewRepository reviewRepository,
            AiSearchConversationRepository conversationRepository,
            AiSearchMessageRepository messageRepository,
            UserRepository userRepository,
            JsonMapper jsonMapper) {
        this.chatPlanner = chatPlanner;
        this.geocodingService = geocodingService;
        this.embeddingProvider = embeddingProvider;
        this.postSearchDocumentService = postSearchDocumentService;
        this.responseComposer = responseComposer;
        this.properties = properties;
        this.postRepository = postRepository;
        this.postSearchDocumentRepository = postSearchDocumentRepository;
        this.amenityRepository = amenityRepository;
        this.roomAmenityRepository = roomAmenityRepository;
        this.roomImageRepository = roomImageRepository;
        this.reviewRepository = reviewRepository;
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.userRepository = userRepository;
        this.jsonMapper = jsonMapper;
        this.vectorRetriever = new VectorRetriever(
                postSearchDocumentRepository, postRepository, embeddingProvider);
        this.hybridRetriever = new HybridRetriever(vectorRetriever);
    }

    /** Thực hiện một lượt tìm kiếm từ câu ngôn ngữ tự nhiên. */
    @Transactional
    public AiRoomSearchResponse search(Long userId, AiRoomSearchRequest request) {
        String message = normalizeMessage(request);

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND,
                        "Không tìm thấy người dùng.", HttpStatus.NOT_FOUND));

        // Serialize search persistence against history deletion across service instances.
        user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND,
                        "Không tìm thấy người dùng.", HttpStatus.NOT_FOUND));

        int page = normalizePage(request.page());
        // A new message continues the active thread so earlier messages stay visible and the
        // assistant keeps context (ChatGPT-like). A fresh conversation is only opened when the
        // client starts one (first message sends no conversationId).
        boolean startNewConversation = page == 0 && request.conversationId() == null;
        AiSearchConversation conversation = resolveConversation(user,
                request.conversationId(), startNewConversation);

        // Context must be read BEFORE this message is persisted, otherwise it appears twice.
        List<ResponseComposer.ConversationTurn> recentTurns = loadRecentTurns(conversation.getId());
        SearchCriteria prior = loadPriorCriteria(conversation.getId());
        AmenityCatalog catalog = loadAmenityCatalog();
        List<String> conversationContext = recentTurns.stream()
                .map(turn -> turn.role() + ": " + turn.content()).toList();

        List<ResponseComposer.ConversationTurn> replyHistory = page == 0 ? recentTurns : List.of();
        if (page == 0) {
            saveMessage(conversation, ROLE_USER, message, null, null);
        }

        // LLM hiểu câu tự nhiên → intent + tiêu chí + câu viết lại; CriteriaGuard loại bỏ mọi
        // con số/địa điểm không có bằng chứng. Rule parser là fallback khi LLM chưa cấu hình.
        ChatPlan plan;
        if (page > 0 && hasAnyCriteria(prior)) {
            // Trang tiếp theo phải dùng đúng tiêu chí đã chốt ở trang đầu — không gọi LLM lại
            // (tránh đổi tiêu chí giữa các trang và tránh tốn thêm lượt gọi).
            plan = new ChatPlan(ChatIntent.MODIFY_SEARCH, true, message, prior.locationText(),
                    prior.keyword(), prior.minPrice(), prior.maxPrice(), prior.minArea(),
                    prior.maxArea(), new ArrayList<>(prior.amenities()), prior.radiusKm(),
                    prior.sort(), null);
        } else {
            plan = chatPlanner.plan(message, prior, conversationContext, catalog.idByCode().keySet());
        }

        if (!plan.shouldSearch()) {
            String answer = plan.directReply() == null || plan.directReply().isBlank()
                    ? "Mình chỉ hỗ trợ tìm phòng trọ. Bạn cho mình biết khu vực và ngân sách nhé."
                    : plan.directReply().trim();
            AiRoomSearchResponse chatResponse = new AiRoomSearchResponse(
                    conversation.getId(), answer, null, List.of(), false,
                    false, false, List.of(), 0, 0, 0, 0, false,
                    "ai-chat", 0);
            if (page == 0) {
                saveMessage(conversation, ROLE_ASSISTANT, answer, null, 0,
                        serializeSnapshot(chatResponse));
            }
            return chatResponse;
        }

        SearchCriteria criteria = plan.toCriteria();
        if (page == 0) {
            SearchCriteria deterministic = chatPlanner.deterministicCriteria(message);
            if (deterministic != null) {
                String detectedLocation = VietnameseTextNormalizer.normalize(deterministic.locationText());
                String plannedLocation = VietnameseTextNormalizer.normalize(criteria.locationText());
                // The rule extractor reads the literal message, so it is the safety net when the
                // LLM drops a place. It also wins when the LLM only identified a broader place
                // contained in the detected one ("Quy Nhơn" vs "Đại học Quy Nhơn").
                boolean planLessSpecific = !detectedLocation.isBlank()
                        && detectedLocation.contains(plannedLocation)
                        && detectedLocation.length() > plannedLocation.length();
                if (planLessSpecific) {
                    criteria.locationText(deterministic.locationText());
                    criteria.locationRequested(true);
                }
                if (criteria.radiusKm() == null && deterministic.radiusKm() != null) {
                    criteria.radiusKm(deterministic.radiusKm());
                }
            }
            if (criteria.radiusKm() == null && isNearUniversityQuery(message, criteria)) {
                // "Gần Đại học Quy Nhơn" without a number needs an explicit default radius so
                // results are actually nearby rather than the whole city.
                criteria.radiusKm(5.0);
            }
            // A follow-up ("rẻ hơn", "thêm máy lạnh", "gần hơn") keeps what the user already
            // asked for; only a message with a brand-new hard criterion starts over.
            if (isFollowUp(plan, deterministic, prior)) {
                inheritMissingCriteria(criteria, prior);
            }
        }
        if (criteria.radiusKm() == null && criteria.locationRequested()
                && VietnameseTextNormalizer.normalize(criteria.locationText()).contains("dai hoc quy nhon")) {
            criteria.radiusKm(5.0);
        }
        String semanticQuery = plan.rewrittenQuery() == null || plan.rewrittenQuery().isBlank()
                ? message : plan.rewrittenQuery();
        LocationResolution location = resolveLocation(criteria);
        if (location.resolved() && isNearUniversityQuery(message, criteria)) {
            // The supplied seed marks the university point but has no campus extent. Keep a
            // deterministic small bounding area around the known campus coordinate.
            double[] radiusBox = GeoUtil.boundingBox(location.latitude(), location.longitude(), 5.0);
            // GeoUtil returns [minLat, maxLat, minLng, maxLng], while the in-memory box checks
            // expect the OSM order [minLng, minLat, maxLng, maxLat].
            double[] universityBox = new double[] {radiusBox[2], radiusBox[0], radiusBox[3], radiusBox[1]};
            location = new LocationResolution(true, true, location.display(), location.latitude(),
                    location.longitude(), universityBox);
            criteria.locationBbox(universityBox);
        }
        if (location.requested() && !location.resolved()) {
            criteria.keyword(sanitizeLocationKeyword(criteria.keyword(), criteria.locationText()));
        }
        clampRadius(criteria);

        // Tiện ích người dùng nêu nhưng danh mục Amenities chưa có mã tương ứng: không lọc cứng,
        // thông báo trung thực (không tự bịa mã hay bỏ im lặng).
        List<String> unsupportedAmenities = criteria.amenities().stream()
                .filter(code -> !catalog.idByCode().containsKey(code))
                .toList();

        // Tiện ích CÓ trong danh mục nhưng hệ thống chưa có bản ghi RoomAmenities nào → không thể
        // xác minh. Lọc cứng sẽ luôn rỗng và ngụ ý sai rằng phòng thiếu tiện ích, nên bỏ lọc và
        // công bố trung thực "chưa có dữ liệu để xác minh".
        boolean amenityDataPresent = !criteria.amenities().isEmpty()
                && roomAmenityRepository.count() > 0;
        List<String> unverifiedAmenities = criteria.amenities().stream()
                .filter(code -> catalog.idByCode().containsKey(code) && !amenityDataPresent)
                .toList();

        rentalhub_be.ai.embedding.EmbeddingResult queryEmbedding = null;
        try {
            queryEmbedding = embeddingProvider.embedResult(buildSemanticQuery(semanticQuery, criteria, catalog));
        } catch (RuntimeException exception) {
            logger.warn("[AI-Search] Embedding provider không khả dụng; dùng kết quả cấu trúc: {}",
                    exception.getMessage());
        }
        List<String> locationTokens = locationEvidenceTokens(criteria);
        List<Long> amenityIds = amenityDataPresent ? resolveAmenityIds(criteria, catalog) : List.of();
        // A requested location is a hard boundary, not a ranking hint. Never broaden to rooms
        // from unrelated cities when a geocoder/address match returns no candidates.
        List<Post> candidates = findCandidates(criteria, location, amenityIds, locationTokens);
        boolean relaxedLocation = false;
        Map<Long, List<String>> amenityNamesByRoom = loadAmenityNamesByRoom(candidates);
        LocationResolution rankingLocation = relaxedLocation
                ? new LocationResolution(false, false, null, null, null, null) : location;
        List<ScoredPost> scored = rankCandidates(
                candidates, queryEmbedding, criteria, rankingLocation, catalog, amenityNamesByRoom,
                amenityDataPresent);

        int size = normalizeSize(request.size());
        sortScored(scored, criteria);

        long totalElements = scored.size();
        int totalPages = (int) Math.ceil((double) totalElements / size);
        List<ScoredPost> slice = slice(scored, page, size);
        List<AiRoomResultDto> results = mapResults(slice, amenityNamesByRoom);

        List<String> sampleTitles = scored.stream()
                .limit(3)
                .map(item -> item.post().getTitle())
                .filter(Objects::nonNull)
                .toList();

        // Retrieved Documents thực sự được đưa vào ngữ cảnh LLM (RAG Context).
        RagContext ragContext = buildRagContext(semanticQuery, slice, amenityNamesByRoom,
                location.resolved() && criteria.radiusKm() == null ? location.bbox() : null);
        ResponseComposer.NarrativeContext narrative = new ResponseComposer.NarrativeContext(
                criteria,
                catalog.nameByCode(),
                results.size(),
                totalElements,
                relaxedLocation,
                List.of(),
                unsupportedAmenities,
                unverifiedAmenities,
                location.requested(),
                location.resolved(),
                location.display(),
                criteria.radiusKm(),
                sampleTitles);
        String answer = replyHistory.isEmpty()
                ? responseComposer.compose(narrative, ragContext)
                : responseComposer.compose(narrative, ragContext, replyHistory);

        AiSearchCriteriaDto criteriaDto = toCriteriaDto(criteria, location);
        boolean hasMore = (long) (page + 1) * size < totalElements;

        AiRoomSearchResponse response = new AiRoomSearchResponse(
                conversation.getId(),
                answer,
                criteriaDto,
                List.of(),
                relaxedLocation,
                location.requested(),
                location.resolved(),
                results,
                page,
                size,
                totalElements,
                totalPages,
                hasMore,
                "ai-chat",
                ragContext.documentCount());
        if (page == 0) {
            saveMessage(conversation, ROLE_ASSISTANT, answer, serializeCriteria(criteriaDto),
                    (int) totalElements, serializeSnapshot(response));
        }
        return response;
    }

    /** Lịch sử hội thoại của người dùng hiện tại. */
    @Transactional(readOnly = true)
    public PageResponse<AiSearchConversationSummary> history(Long userId, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(size, 50));
        Page<AiSearchConversationSummary> summaries = conversationRepository
                .findConversationSummaries(userId, PageRequest.of(safePage, safeSize))
                .map(item -> new AiSearchConversationSummary(item.getId(), item.getTitle(), item.getPreview(),
                        item.getUpdatedAt(), item.getMessageCount()));
        return PageResponse.of(summaries);
    }

    /** Mở lại các lượt chat và kết quả đã chụp trong một hội thoại của đúng người dùng. */
    @Transactional(readOnly = true)
    public AiSearchConversationHistory history(Long userId, Long conversationId) {
        AiSearchConversation conversation = requireOwnedConversation(userId, conversationId);
        List<AiSearchMessageResponse> messages = messageRepository
                .findByConversation_IdOrderByCreatedAtAscIdAsc(conversation.getId())
                .stream()
                .map(this::toMessageResponse)
                .toList();
        return new AiSearchConversationHistory(conversation.getId(), messages);
    }

    @Transactional
    public void deleteHistory(Long userId) {
        User user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND,
                        "Không tìm thấy người dùng.", HttpStatus.NOT_FOUND));
        messageRepository.deleteAllByUserId(user.getId());
        conversationRepository.deleteAllByUserId(user.getId());
    }

    /** Tuỳ chọn cho giao diện: tiện ích có thật, kiểu sắp xếp, câu mẫu. */
    @Transactional(readOnly = true)
    public AiSearchOptionsResponse options() {
        List<AiSearchOptionsResponse.AmenityOption> amenities = amenityRepository
                .findByActiveTrueOrderByCategoryAscNameAsc()
                .stream()
                .map(item -> new AiSearchOptionsResponse.AmenityOption(
                        item.getCode(), item.getName(), item.getCategory()))
                .toList();

        return new AiSearchOptionsResponse(
                amenities,
                List.of(SORT_RELEVANCE, SORT_PRICE_ASC, SORT_PRICE_DESC,
                        SORT_AREA_ASC, SORT_AREA_DESC, SORT_NEWEST),
                List.of(
                        "Phòng trọ gần Đại học Quy Nhơn dưới 2 triệu, có máy lạnh",
                        "Tìm phòng 25m2 ở Quy Nhơn giá 1.5-2.5 triệu có chỗ để xe",
                        "Phòng có gác lửng, cho nấu ăn, trong bán kính 3km quanh Chợ Lớn",
                        "Phòng trọ rẻ nhất gần Khu công nghiệp Nhơn Bình"));
    }

    private AiSearchConversation requireOwnedConversation(Long userId, Long conversationId) {
        AiSearchConversation conversation = conversationRepository.findById(conversationId)
                .orElseThrow(() -> new AppException(ErrorCode.VALIDATION_FAILED,
                        "Không tìm thấy hội thoại.", HttpStatus.NOT_FOUND));
        if (conversation.getUser() == null || !Objects.equals(conversation.getUser().getId(), userId)) {
            throw new AppException(ErrorCode.AUTH_FORBIDDEN,
                    "Bạn không có quyền truy cập hội thoại này.", HttpStatus.FORBIDDEN);
        }
        return conversation;
    }

    private AiSearchMessageResponse toMessageResponse(AiSearchMessage message) {
        return new AiSearchMessageResponse(message.getId(), message.getRole(), message.getContent(),
                message.getCreatedAt(), deserializeCriteria(message.getCriteriaJson()), message.getResultCount(),
                deserializeSnapshot(message.getSnapshotJson()));
    }

    private AiSearchCriteriaDto deserializeCriteria(String json) {
        if (json == null || json.isBlank()) return null;
        try {
            return jsonMapper.readValue(json, AiSearchCriteriaDto.class);
        } catch (Exception exception) {
            logger.debug("[AI-Search] Bỏ qua criteriaJson lịch sử không đọc được: {}", exception.getMessage());
            return null;
        }
    }

    private AiRoomSearchResponse deserializeSnapshot(String json) {
        if (json == null || json.isBlank()) return null;
        try {
            return jsonMapper.readValue(json, AiRoomSearchResponse.class);
        } catch (Exception exception) {
            logger.debug("[AI-Search] Bỏ qua snapshot lịch sử không đọc được: {}", exception.getMessage());
            return null;
        }
    }

    private List<ResponseComposer.ConversationTurn> loadRecentTurns(Long conversationId) {
        List<AiSearchMessage> recent = Optional.ofNullable(
                messageRepository.findTop8ByConversation_IdOrderByIdDesc(conversationId)).orElseGet(List::of);
        List<ResponseComposer.ConversationTurn> turns = new ArrayList<>(recent.size());
        for (int index = recent.size() - 1; index >= 0; index--) {
            AiSearchMessage message = recent.get(index);
            turns.add(new ResponseComposer.ConversationTurn(message.getRole(), message.getContent()));
        }
        return turns;
    }

    /** Bổ sung tiêu chí đã nhớ để câu hỏi nối tiếp ngắn vẫn tạo được truy vấn embedding có nghĩa. */
    private String buildSemanticQuery(String message, SearchCriteria criteria, AmenityCatalog catalog) {
        List<String> context = new ArrayList<>();
        if (criteria.keyword() != null && !criteria.keyword().isBlank()) context.add(criteria.keyword());
        if (criteria.minPrice() != null) context.add("giá từ " + criteria.minPrice().toPlainString() + " đồng");
        if (criteria.maxPrice() != null) context.add("giá dưới " + criteria.maxPrice().toPlainString() + " đồng");
        if (criteria.minArea() != null) context.add("diện tích từ " + criteria.minArea().toPlainString() + " mét vuông");
        if (criteria.maxArea() != null) context.add("diện tích dưới " + criteria.maxArea().toPlainString() + " mét vuông");
        if (criteria.locationText() != null && !criteria.locationText().isBlank()) {
            context.add("khu vực " + criteria.locationText());
        }
        for (String code : criteria.amenities()) {
            context.add(catalog.nameByCode().getOrDefault(code, code));
        }
        if (context.isEmpty()) return message;
        return message + ". Tiêu chí đang trao đổi: " + String.join(", ", context);
    }

    private String normalizeMessage(AiRoomSearchRequest request) {
        String message = request == null ? null : request.message();
        if (message == null || message.isBlank()) {
            throw new AppException(ErrorCode.VALIDATION_FAILED,
                    "Vui lòng nhập nội dung tìm phòng.", HttpStatus.BAD_REQUEST);
        }
        String trimmed = message.trim();
        return trimmed.length() <= MAX_MESSAGE_LENGTH ? trimmed : trimmed.substring(0, MAX_MESSAGE_LENGTH);
    }

    private AiSearchConversation resolveConversation(User user, Long conversationId, boolean createNew) {
        if (conversationId != null) {
            AiSearchConversation conversation = conversationRepository.findById(conversationId)
                    .orElseThrow(() -> new AppException(ErrorCode.VALIDATION_FAILED,
                            "Không tìm thấy hội thoại.", HttpStatus.NOT_FOUND));
            if (conversation.getUser() == null
                    || !Objects.equals(conversation.getUser().getId(), user.getId())) {
                throw new AppException(ErrorCode.AUTH_FORBIDDEN,
                        "Bạn không có quyền truy cập hội thoại này.", HttpStatus.FORBIDDEN);
            }
            return conversation;
        }
        Optional<AiSearchConversation> latestConversation = createNew ? Optional.empty()
                : conversationRepository.findFirstByUser_IdOrderByIdDesc(user.getId());
        if (latestConversation.isPresent()) return latestConversation.get();

        User lockedUser = user;
        if (!createNew) {
            latestConversation = conversationRepository.findLatestForUpdateByUserId(lockedUser.getId());
            if (latestConversation.isPresent()) return latestConversation.get();
        }

        AiSearchConversation conversation = new AiSearchConversation();
        conversation.setUser(lockedUser);
        return conversationRepository.save(conversation);
    }

    private SearchCriteria loadPriorCriteria(Long conversationId) {
        List<AiSearchMessage> recent = Optional.ofNullable(messageRepository
                .findTop10ByConversation_IdAndRoleInOrderByIdDesc(conversationId, List.of(ROLE_ASSISTANT)))
                .orElseGet(List::of);
        for (AiSearchMessage message : recent) {
            String json = message.getCriteriaJson();
            if (json != null && !json.isBlank()) {
                try {
                    AiSearchCriteriaDto dto = jsonMapper.readValue(json, AiSearchCriteriaDto.class);
                    return fromCriteriaDto(dto);
                } catch (Exception exception) {
                    logger.debug("[AI-Search] Bỏ qua criteriaJson không đọc được: {}", exception.getMessage());
                }
            }
        }
        return new SearchCriteria();
    }

    private boolean hasAnyCriteria(SearchCriteria criteria) {
        return criteria != null && (criteria.keyword() != null
                || criteria.locationRequested()
                || criteria.minPrice() != null
                || criteria.maxPrice() != null
                || criteria.minArea() != null
                || criteria.maxArea() != null
                || criteria.radiusKm() != null
                || !criteria.amenities().isEmpty());
    }

    /**
     * A follow-up keeps the criteria of the previous turn unless the new message clearly starts a
     * different search (a new location/price/area/radius). Amenity or keyword tweaks alone refine
     * the current search instead of dropping its location and budget.
     */
    private boolean isFollowUp(ChatPlan plan, SearchCriteria detected, SearchCriteria prior) {
        if (plan == null || !hasAnyCriteria(prior)) {
            return false;
        }
        if (plan.intent() == ChatIntent.MODIFY_SEARCH) {
            return true;
        }
        boolean newHardCriteria = detected != null && (detected.locationRequested()
                || detected.minPrice() != null || detected.maxPrice() != null
                || detected.minArea() != null || detected.maxArea() != null
                || detected.radiusKm() != null
                || (detected.sort() != null && !detected.sort().isBlank()));
        return !newHardCriteria;
    }

    /** Fill empty fields from the previous turn so a short follow-up still uses full criteria. */
    private SearchCriteria inheritMissingCriteria(SearchCriteria criteria, SearchCriteria prior) {
        if (criteria == null || prior == null) {
            return criteria;
        }
        if ((criteria.locationText() == null || criteria.locationText().isBlank())
                && prior.locationRequested() && prior.locationText() != null
                && !prior.locationText().isBlank()) {
            criteria.locationText(prior.locationText());
            criteria.locationRequested(true);
        }
        if (criteria.keyword() == null || criteria.keyword().isBlank()) {
            criteria.keyword(prior.keyword());
        }
        if (criteria.minPrice() == null) criteria.minPrice(prior.minPrice());
        if (criteria.maxPrice() == null) criteria.maxPrice(prior.maxPrice());
        if (criteria.minArea() == null) criteria.minArea(prior.minArea());
        if (criteria.maxArea() == null) criteria.maxArea(prior.maxArea());
        if (criteria.radiusKm() == null) criteria.radiusKm(prior.radiusKm());
        if (criteria.sort() == null || criteria.sort().isBlank()) criteria.sort(prior.sort());
        if (criteria.amenities().isEmpty()) {
            for (String amenity : prior.amenities()) {
                criteria.addAmenity(amenity);
            }
        }
        return criteria;
    }

    private LocationResolution resolveLocation(SearchCriteria criteria) {
        if (!criteria.locationRequested()) {
            return new LocationResolution(false, false, null, null, null, null);
        }
        String text = criteria.locationText();
        if (text == null || text.isBlank()) {
            return new LocationResolution(true, false, null, null, null, null);
        }
        Optional<GeoPoint> point = geocodingService.resolve(text);
        if (point.isPresent()) {
            GeoPoint geo = point.get();
            criteria.coordinates(geo.latitude(), geo.longitude());
            criteria.locationBbox(geo.bbox());
            String display = geo.displayName() != null && !geo.displayName().isBlank()
                    ? geo.displayName() : text;
            return new LocationResolution(true, true, display, geo.latitude(), geo.longitude(), geo.bbox());
        }
        return new LocationResolution(true, false, text, null, null, null);
    }

    private void clampRadius(SearchCriteria criteria) {
        Double radius = criteria.radiusKm();
        if (radius == null) {
            return;
        }
        if (radius <= 0 || radius.isNaN() || radius.isInfinite()) {
            criteria.radiusKm(null);
            return;
        }
        criteria.radiusKm(Math.min(radius, properties.maxRadiusKm()));
    }

    private List<String> locationTokens(SearchCriteria criteria) {
        String requestedLocation = criteria.locationText();
        if (requestedLocation == null || requestedLocation.isBlank()) return List.of();
        String normalized = VietnameseTextNormalizer.normalize(requestedLocation);
        Set<String> tokens = new LinkedHashSet<>();
        for (String token : normalized.split(" ")) {
            if (token.length() >= 3 && !VietnameseConceptDictionary.STOPWORDS.contains(token)) {
                tokens.add(token);
            }
        }
        // If the parser extracted a generic fragment such as "thanh pho", don't create a
        // near-empty hard filter from administrative words alone.
        return tokens.stream().anyMatch(token -> !List.of("thanh", "pho", "tp", "tinh", "quan", "huyen",
                "phuong", "xa", "khu", "vuc").contains(token)) ? new ArrayList<>(tokens) : List.of();
    }

    private List<String> locationEvidenceTokens(SearchCriteria criteria) {
        if (criteria == null || criteria.locationText() == null || criteria.locationText().isBlank()) {
            return List.of();
        }
        String location = VietnameseTextNormalizer.normalize(criteria.locationText())
                .replaceFirst("^(thanh pho|tp|tinh|quan|huyen|phuong|thi xa)\\s+", "")
                .trim();
        // The street type is usually omitted from stored street addresses ("Đường Vũ Bảo"
        // versus "22 Vũ Bảo"). Match the street name itself, not this descriptive prefix.
        location = location.replaceFirst("^(duong pho|duong|pho|dai lo|hem|ngo)\\s+", "").trim();
        if (location.isBlank()) return List.of();

        // Keep these as phrase alternatives. Do not pass city names through the NLU stop-word
        // tokenizer: it can remove short but essential components (e.g. "Hồ") and disable the
        // mandatory address filter entirely.
        if (location.equals("ho chi minh") || location.equals("sai gon")
                || location.equals("hcm") || location.equals("tphcm")) {
            return List.of("ho chi minh", "sai gon", "hcm", "tphcm");
        }
        if (location.equals("ha noi") || location.equals("hn")) return List.of("ha noi");
        if (location.equals("da nang") || location.equals("dn")) return List.of("da nang");
        return List.of(location);
    }

    private boolean isCityOrProvinceRequest(SearchCriteria criteria) {
        if (criteria == null || criteria.locationText() == null) return false;
        String location = VietnameseTextNormalizer.normalize(criteria.locationText());
        if (location.matches("^(thanh pho|tp|tinh|thi xa|quan|huyen)\\s+.+")) return true;
        String withoutPrefix = location.replaceFirst("^(thanh pho|tp|tinh|thi xa|quan|huyen)\\s+", "");
        return List.of("ho chi minh", "sai gon", "hcm", "tphcm", "ha noi", "da nang",
                "quy nhon", "vung tau", "can tho", "hai phong", "nha trang", "da lat",
                "bien hoa", "thu duc").contains(withoutPrefix);
    }

    private boolean isNearUniversityQuery(String message, SearchCriteria criteria) {
        String query = VietnameseTextNormalizer.normalize(message);
        String location = VietnameseTextNormalizer.normalize(criteria.locationText());
        return (query.contains("gan dai hoc quy nhon") || query.contains("gan dh quy nhon")
                || query.contains("gan truong dai hoc quy nhon"))
                && (location.contains("dai hoc quy nhon") || location.contains("dh quy nhon"));
    }

    private String sanitizeLocationKeyword(String keyword, String location) {
        if (keyword == null || keyword.isBlank()) return keyword;
        String cleaned = VietnameseTextNormalizer.normalize(keyword);
        for (String token : VietnameseTextNormalizer.tokens(location)) {
            cleaned = cleaned.replaceAll("(?<![\\w])" + java.util.regex.Pattern.quote(token)
                    + "(?![\\w])", " ");
        }
        cleaned = cleaned.replaceAll("\\s+", " ").trim();
        return cleaned.isBlank() ? null : cleaned;
    }

    private List<Long> resolveAmenityIds(SearchCriteria criteria, AmenityCatalog catalog) {
        List<Long> ids = new ArrayList<>();
        for (String code : criteria.amenities()) {
            Long id = catalog.idByCode().get(code);
            if (id != null) {
                ids.add(id);
            }
        }
        return ids;
    }

    private List<Post> findCandidates(SearchCriteria criteria, LocationResolution location,
            List<Long> amenityIds, List<String> locationTokens) {
        boolean applyAmenities = !amenityIds.isEmpty();
        boolean applyArea = criteria.minArea() != null || criteria.maxArea() != null;
        boolean applyPrice = criteria.minPrice() != null || criteria.maxPrice() != null;
        // Bán kính/địa danh đã xác minh và khớp địa chỉ fallback đều là phạm vi bắt buộc.
        boolean applyLocation = criteria.radiusKm() == null && !locationTokens.isEmpty()
                || criteria.radiusKm() != null && criteria.hasCoordinates();

        List<Post> posts;
        if (applyLocation && criteria.radiusKm() == null && !locationTokens.isEmpty()) {
            // Address text is the location authority for city searches; bounding boxes and hostel
            // coordinates can be stale and must not hide a listing whose stored address matches.
            posts = fetch(criteria, amenityIds, locationEvidenceTokens(criteria),
                    applyAmenities, true, applyArea, applyPrice);
        } else {
            posts = fetch(criteria, amenityIds, locationTokens,
                    applyAmenities, applyLocation, applyArea, applyPrice);
        }

        // Defense in depth: candidate query/ranking bugs must never turn a city-scoped request
        // into global results. Address fields are authoritative; stale coordinates and listing
        // titles cannot override a contradictory stored province.
        if (isCityOrProvinceRequest(criteria) && !locationTokens.isEmpty()) {
            List<String> addressPhrases = locationEvidenceTokens(criteria);
            posts = posts.stream()
                    .filter(post -> PostSearchSpecifications.addressMatchesAnyPhrase(post, addressPhrases))
                    .toList();
        }

        // Không có bán kính: giữ phòng trong bbox địa danh. Có bán kính: kiểm tra Haversine.
        if (criteria.hasCoordinates() && criteria.radiusKm() != null) {
            double radiusKm = criteria.radiusKm();
            posts = posts.stream().filter(post -> withinRadius(post, criteria, radiusKm)).toList();
        }
        return posts;
    }

    /** Địa danh đã được geocoder xác minh là phạm vi bắt buộc; không trộn phòng ở tỉnh khác. */
    private boolean withinLocationBox(Post post, double[] bbox) {
        Hostel hostel = post.getRoom().getHostel();
        if (hostel == null || hostel.getLatitude() == null || hostel.getLongitude() == null) {
            return false;
        }
        double latitude = hostel.getLatitude().doubleValue();
        double longitude = hostel.getLongitude().doubleValue();
        return latitude >= bbox[1] && latitude <= bbox[3]
                && longitude >= bbox[0] && longitude <= bbox[2];
    }

    /** Điều kiện bắt buộc theo bán kính: khoảng cách Haversine thực tế ≤ bán kính yêu cầu. */
    private boolean withinRadius(Post post, SearchCriteria criteria, double radiusKm) {
        Hostel hostel = post.getRoom().getHostel();
        if (hostel == null || hostel.getLatitude() == null || hostel.getLongitude() == null) {
            // Thiếu toạ độ → không thể xác minh nằm trong bán kính → loại (không suy đoán).
            return false;
        }
        double distance = GeoUtil.haversineKm(criteria.latitude(), criteria.longitude(),
                hostel.getLatitude().doubleValue(), hostel.getLongitude().doubleValue());
        return distance <= radiusKm;
    }

    private List<Post> fetch(SearchCriteria criteria, List<Long> amenityIds, List<String> locationTokens,
            boolean applyAmenities, boolean applyLocation, boolean applyArea, boolean applyPrice) {
        Specification<Post> specification = PostSearchSpecifications.publicScope();

        if (applyPrice) {
            specification = specification.and(
                    PostSearchSpecifications.priceRange(criteria.minPrice(), criteria.maxPrice()));
        }
        if (applyArea) {
            specification = specification.and(
                    PostSearchSpecifications.areaRange(criteria.minArea(), criteria.maxArea()));
        }
        if (applyAmenities) {
            List<Long> roomIds = roomAmenityRepository.findRoomIdsHavingAllAmenities(amenityIds, amenityIds.size());
            specification = specification.and(PostSearchSpecifications.roomIdIn(roomIds));
        }
        if (applyLocation) {
            if (criteria.hasCoordinates() && criteria.radiusKm() != null) {
                LocationBoxRole boxRole = locationBoxRole(criteria);
                if (boxRole == LocationBoxRole.FILTER) {
                    double[] box = GeoUtil.boundingBox(
                            criteria.latitude(), criteria.longitude(), criteria.radiusKm());
                    specification = specification.and(
                            PostSearchSpecifications.withinBoundingBox(box[0], box[1], box[2], box[3]));
                }
            } else {
                specification = specification.and(
                        PostSearchSpecifications.locationTextMatchesAnyPhrase(locationEvidenceTokens(criteria)));
            }
        }

        Pageable pageable = PageRequest.of(0, Math.max(1, properties.maxCandidates()),
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
        return postRepository.findAll(specification, pageable).getContent();
    }

    /**
     * Địa danh đã có bbox xác minh là phạm vi lọc; khi có bán kính, dùng hộp tròn quanh điểm tâm
     * và kiểm tra Haversine sau truy vấn để đúng khoảng cách yêu cầu.
     */
    private LocationBoxRole locationBoxRole(SearchCriteria criteria) {
        if (criteria.locationBbox() == null) {
            return LocationBoxRole.NONE;
        }
        return LocationBoxRole.FILTER;
    }

    private List<ScoredPost> rankCandidates(List<Post> posts,
            rentalhub_be.ai.embedding.EmbeddingResult queryEmbedding,
            SearchCriteria criteria,
            LocationResolution location, AmenityCatalog catalog, Map<Long, List<String>> amenityNamesByRoom,
            boolean amenityVerifiable) {        if (posts.isEmpty()) {
            return new ArrayList<>();
        }

        String embeddingModel = queryEmbedding == null ? null : queryEmbedding.model();
        double[] queryVector = queryEmbedding == null ? new double[0] : queryEmbedding.vector();
        Map<Long, double[]> indexedVectors = queryEmbedding == null
                ? Map.of() : loadIndexedVectors(posts, embeddingModel, queryEmbedding.dimensions());

        // Hybrid Retrieval: kênh cấu trúc (điều kiện bắt buộc) + kênh vector (ngữ nghĩa) hợp nhất RRF.
        // Kênh vector bị chặn bởi tập ứng viên cấu trúc nên không phá vỡ điều kiện bắt buộc.
        HybridRetriever.HybridResult hybrid = hybridRetriever.retrieve(posts,
                new HybridRetriever.HybridQuery(queryVector, criteria, location.resolved(),
                        location.latitude(), location.longitude(), amenityNamesByRoom, catalog.nameByCode(),
                        amenityVerifiable), embeddingModel);

        Reranker.RerankContext rerankContext = new Reranker.RerankContext(criteria, location.requested(),
                location.resolved(), location.display(), amenityNamesByRoom, catalog.nameByCode(),
                hybrid.vectorChannelUsed(), amenityVerifiable);

        List<ScoredPost> scored = new ArrayList<>(posts.size());
        for (Post post : posts) {
            Room room = post.getRoom();
            Hostel hostel = room.getHostel();

            double[] documentVector = indexedVectors.get(post.getId());
            boolean semanticAvailable = documentVector != null;
            double semantic = semanticAvailable
                    ? Reranker.normalizeSemantic(EmbeddingMath.cosine(queryVector, documentVector)) : 0.0;

            Double distanceKm = null;
            if (location.resolved() && hostel.getLatitude() != null && hostel.getLongitude() != null) {
                distanceKm = GeoUtil.haversineKm(
                        location.latitude(), location.longitude(),
                        hostel.getLatitude().doubleValue(), hostel.getLongitude().doubleValue());
            }

            // Phòng nằm trong hộp bao địa danh đã xác minh = đúng khu vực; phòng ngoài hộp bao
            // (đặc biệt khác tỉnh/thành) chỉ được coi là gợi ý mở rộng, không phải kết quả chính.
            LocationMatch locationMatch = matchLocationBox(location.bbox(), hostel);

            Reranker.RerankOutcome outcome = Reranker.rerank(
                    rerankContext, post, semantic, distanceKm, hybrid.fusion(post.getId()),
                    semanticAvailable);
            double lexical = lexicalRelevance(post, criteria, amenityNamesByRoom.getOrDefault(
                    room.getId(), List.of()));
            double score = outcome.score() * 0.72 + lexical * 0.28 + locationMatch.bonus();
            List<String> reasons = new ArrayList<>(outcome.reasons());
            reasons.addAll(locationMatch.reasons());
            scored.add(new ScoredPost(post, outcome.semanticScore(), distanceKm, score, reasons));
        }
        return scored;
    }

    private double lexicalRelevance(Post post, SearchCriteria criteria, List<String> amenityNames) {
        String query = VietnameseTextNormalizer.normalize(
                (criteria.keyword() == null ? "" : criteria.keyword()) + " "
                        + (criteria.locationText() == null ? "" : criteria.locationText()));
        List<String> tokens = VietnameseTextNormalizer.tokens(query).stream()
                .filter(token -> token.length() > 1)
                .filter(token -> !List.of("tim", "kiem", "phong", "tro", "thue", "can", "o", "tai")
                        .contains(token))
                .distinct().toList();
        if (tokens.isEmpty()) return 0.0;
        Room room = post.getRoom();
        Hostel hostel = room.getHostel();
        List<String> fields = List.of(
                normalizeField(post.getTitle()),
                normalizeField(room.getName() + " " + room.getDescription()),
                normalizeField(post.getDescription()),
                normalizeField(String.join(" ", amenityNames)),
                normalizeField(hostel.getAddress() + " " + hostel.getWard() + " " + hostel.getProvince()));
        double[] weights = {0.30, 0.15, 0.20, 0.15, 0.20};
        double score = 0.0;
        int coverage = 0;
        for (String token : tokens) {
            double best = 0.0;
            for (int i = 0; i < fields.size(); i++) {
                if (fields.get(i).contains(token)) best = Math.max(best, weights[i]);
            }
            if (best > 0) coverage++;
            score += best;
        }
        return Math.min(1.0, score / tokens.size() / 0.30 * 0.65
                + ((double) coverage / tokens.size()) * 0.35);
    }

    private String normalizeField(String value) {
        return VietnameseTextNormalizer.normalize(value);
    }

    private Map<Long, double[]> loadIndexedVectors(List<Post> posts, String embeddingModel, int expectedDimensions) {
        List<Long> postIds = posts.stream().map(Post::getId).toList();
        Map<Long, double[]> vectors = new HashMap<>();
        for (PostSearchDocument document : postSearchDocumentRepository.findAllById(postIds)) {
            String embedding = document.getEmbedding();
            if (embedding == null || embedding.isBlank()
                    || !PostSearchDocumentService.STATUS_SYNCED.equals(document.getSyncStatus())
                    || !embeddingModel.equals(document.getEmbeddingModel())) {
                continue;
            }
            try {
                double[] vector = EmbeddingMath.decode(embedding);
                if (vector.length == document.getDimensions() && vector.length == expectedDimensions) {
                    vectors.put(document.getId(), vector);
                }
            } catch (IllegalArgumentException exception) {
                logger.warn("[AI-Search] Bỏ qua vector không hợp lệ của bài đăng {}", document.getId());
            }
        }
        return vectors;
    }

    private Map<Long, List<String>> loadAmenityNamesByRoom(List<Post> posts) {
        List<Long> roomIds = posts.stream().map(post -> post.getRoom().getId()).distinct().toList();
        if (roomIds.isEmpty()) {
            return Map.of();
        }
        List<RoomAmenity> links = roomAmenityRepository.findByRoomIdIn(roomIds);
        if (links.isEmpty()) {
            return Map.of();
        }
        Set<Long> amenityIds = links.stream().map(RoomAmenity::getAmenityId).collect(Collectors.toSet());
        Map<Long, String> nameById = amenityRepository.findAllById(amenityIds).stream()
                .collect(Collectors.toMap(Amenity::getId, Amenity::getName, (a, b) -> a));

        Map<Long, List<String>> result = new HashMap<>();
        for (RoomAmenity link : links) {
            String name = nameById.get(link.getAmenityId());
            if (name != null) {
                result.computeIfAbsent(link.getRoomId(), key -> new ArrayList<>()).add(name);
            }
        }
        return result;
    }

    private void sortScored(List<ScoredPost> scored, SearchCriteria criteria) {
        String sort = criteria.sort() == null ? SORT_RELEVANCE : criteria.sort();
        Comparator<ScoredPost> comparator = switch (sort) {
            case SORT_PRICE_ASC -> Comparator.comparing(
                    item -> item.post().getRoom().getPrice(), Comparator.nullsLast(BigDecimal::compareTo));
            case SORT_PRICE_DESC -> Comparator.comparing(
                    (ScoredPost item) -> item.post().getRoom().getPrice(),
                    Comparator.nullsLast(Comparator.reverseOrder()));
            case SORT_AREA_ASC -> Comparator.comparing(
                    item -> item.post().getRoom().getArea(), Comparator.nullsLast(BigDecimal::compareTo));
            case SORT_AREA_DESC -> Comparator.comparing(
                    (ScoredPost item) -> item.post().getRoom().getArea(),
                    Comparator.nullsLast(Comparator.reverseOrder()));
            case SORT_NEWEST -> Comparator.comparing(
                    (ScoredPost item) -> item.post().getCreatedAt(),
                    Comparator.nullsLast(Comparator.reverseOrder()));
            case SORT_NEAREST -> Comparator
                    .comparing(ScoredPost::distanceKm, Comparator.nullsLast(Double::compareTo))
                    .thenComparing(Comparator.comparingDouble(ScoredPost::score).reversed());
            default -> Comparator
                    .comparingDouble(ScoredPost::score).reversed()
                    .thenComparing(item -> item.distanceKm(), Comparator.nullsLast(Double::compareTo))
                    .thenComparing(item -> item.post().getRoom().getPrice(),
                            Comparator.nullsLast(BigDecimal::compareTo));
        };
        comparator = comparator.thenComparing((ScoredPost item) -> item.post().getId(),
                Comparator.nullsLast(Comparator.reverseOrder()));
        scored.sort(comparator);
    }

    private List<ScoredPost> slice(List<ScoredPost> scored, int page, int size) {
        int from = Math.min(page * size, scored.size());
        int to = Math.min(from + size, scored.size());
        return scored.subList(from, to);
    }

    private List<AiRoomResultDto> mapResults(List<ScoredPost> slice, Map<Long, List<String>> amenityNamesByRoom) {
        if (slice.isEmpty()) {
            return List.of();
        }

        List<Long> roomIds = slice.stream().map(item -> item.post().getRoom().getId()).distinct().toList();
        Map<Long, List<String>> imageUrlsByRoom = new HashMap<>();
        for (RoomImage image : roomImageRepository.findCoverCandidatesByRoomIds(roomIds)) {
            Long roomId = image.getRoom().getId();
            imageUrlsByRoom.computeIfAbsent(roomId, key -> new ArrayList<>()).add(image.getImageUrl());
        }
        Map<Long, String> coverByRoom = new HashMap<>();
        for (Long roomId : roomIds) {
            coverByRoom.put(roomId, CoverImagePicker.pickOrPlaceholder(
                    roomId, imageUrlsByRoom.getOrDefault(roomId, List.of())));
        }

        Map<Long, ReviewRepository.OwnerReviewSummary> ownerSummaries = new HashMap<>();
        List<AiRoomResultDto> results = new ArrayList<>(slice.size());
        for (ScoredPost item : slice) {
            Post post = item.post();
            Room room = post.getRoom();
            Hostel hostel = room.getHostel();
            User owner = hostel.getOwner();

            double[] ownerStats = ownerStats(owner, ownerSummaries);

            results.add(new AiRoomResultDto(
                    post.getId(),
                    room.getId(),
                    hostel.getId(),
                    hostel.getName(),
                    hostel.getAddress(),
                    hostel.getWard(),
                    hostel.getProvince(),
                    room.getName(),
                    room.getPrice(),
                    room.getDeposit(),
                    room.getArea(),
                    post.getTitle(),
                    post.getDescription(),
                    coverByRoom.get(room.getId()),
                    item.distanceKm() == null ? null : round(item.distanceKm(), 2),
                    (int) Math.round(clamp(item.score()) * 100),
                    (int) Math.round(clamp(item.semantic()) * 100),
                    true,
                    item.reasons(),
                    owner == null ? null : owner.getId(),
                    owner == null ? null : owner.getFullName(),
                    ownerStats[0],
                    (long) ownerStats[1],
                    post.getCreatedAt(),
                    post.getUpdatedAt(),
                    amenityNamesByRoom.getOrDefault(room.getId(), List.of())));
        }
        return results;
    }

    /** Dựng RAG Context (Retrieved Documents) để đưa vào ngữ cảnh LLM — nội dung thật, đã làm sạch. */
    private RagContext buildRagContext(String message, List<ScoredPost> slice,
            Map<Long, List<String>> amenityNamesByRoom, double[] locationBbox) {
        List<RagDocument> documents = new ArrayList<>(slice.size());
        for (ScoredPost item : slice) {
            Post post = item.post();
            Room room = post.getRoom();
            Hostel hostel = room.getHostel();
            List<String> reasons = new ArrayList<>(item.reasons());
            // Ghi rõ trạng thái vị trí so với địa danh đã xác minh để LLM không diễn đạt sai.
            String position = locationPosition(item.post(), locationBbox);
            if (position != null) {
                reasons.add(position);
            }
            documents.add(new RagDocument(
                    post.getId(),
                    room.getId(),
                    hostel.getOwner() == null ? null : hostel.getOwner().getId(),
                    post.getTitle(),
                    room.getName(),
                    post.getDescription(),
                    room.getPrice(),
                    room.getArea(),
                    joinAddress(hostel),
                    amenityNamesByRoom.getOrDefault(room.getId(), List.of()),
                    item.distanceKm() == null ? null : round(item.distanceKm(), 2),
                    item.distanceKm() == null ? null : "đường chim bay (Haversine)",
                    reasons,
                    Math.round(clamp(item.score()) * 100),
                    item.semantic()));
        }
        return RagContextBuilder.build(message, documents);
    }

    /** Mô tả vị trí phòng so với hộp bao địa danh (nếu đã xác minh); null = không nhận xét. */
    private String locationPosition(Post post, double[] bbox) {
        if (bbox == null) {
            return null;
        }
        Hostel hostel = post.getRoom().getHostel();
        if (hostel == null || hostel.getLatitude() == null || hostel.getLongitude() == null) {
            return null;
        }
        double lat = hostel.getLatitude().doubleValue();
        double lon = hostel.getLongitude().doubleValue();
        boolean inside = lat >= bbox[1] && lat <= bbox[3] && lon >= bbox[0] && lon <= bbox[2];
        return inside ? "Nằm trong khu vực bạn tìm" : "Nằm ngoài khu vực bạn tìm (gợi ý mở rộng)";
    }

    private String joinAddress(Hostel hostel) {
        List<String> parts = new ArrayList<>();
        for (String part : new String[] {hostel.getAddress(), hostel.getWard(), hostel.getProvince()}) {
            if (part != null && !part.isBlank()) {
                parts.add(part.trim());
            }
        }
        return String.join(", ", parts);
    }

    private double[] ownerStats(User owner, Map<Long, ReviewRepository.OwnerReviewSummary> cache) {
        if (owner == null) {
            return new double[] {0.0, 0};
        }
        ReviewRepository.OwnerReviewSummary summary = cache.computeIfAbsent(
                owner.getId(), reviewRepository::summarizeByOwner);
        if (summary == null) {
            return new double[] {0.0, 0};
        }
        Double rating = summary.getOwnerAverageRating();
        if (rating == null || rating <= 0) {
            rating = summary.getAverageRating();
        }
        long total = summary.getTotalReviews() == null ? 0 : summary.getTotalReviews();
        return new double[] {round(rating == null ? 0.0 : rating, 2), total};
    }

    private AmenityCatalog loadAmenityCatalog() {
        Map<String, Long> idByCode = new LinkedHashMap<>();
        Map<Long, String> nameById = new LinkedHashMap<>();
        Map<String, String> nameByCode = new LinkedHashMap<>();
        for (Amenity amenity : amenityRepository.findByActiveTrueOrderByCategoryAscNameAsc()) {
            idByCode.put(amenity.getCode(), amenity.getId());
            nameById.put(amenity.getId(), amenity.getName());
            nameByCode.put(amenity.getCode(), amenity.getName());
        }
        return new AmenityCatalog(idByCode, nameById, nameByCode);
    }

    private AiSearchCriteriaDto toCriteriaDto(SearchCriteria criteria, LocationResolution location) {
        String locationDisplay = location.display() != null ? location.display() : criteria.locationText();
        return new AiSearchCriteriaDto(
                criteria.keyword(),
                criteria.minPrice(),
                criteria.maxPrice(),
                criteria.minArea(),
                criteria.maxArea(),
                criteria.amenities(),
                locationDisplay,
                criteria.radiusKm(),
                criteria.sort() == null ? SORT_RELEVANCE : criteria.sort(),
                location.resolved());
    }

    private SearchCriteria fromCriteriaDto(AiSearchCriteriaDto dto) {
        SearchCriteria criteria = new SearchCriteria();
        if (dto == null) {
            return criteria;
        }
        criteria.keyword(dto.keyword());
        criteria.minPrice(dto.minPrice());
        criteria.maxPrice(dto.maxPrice());
        criteria.minArea(dto.minArea());
        criteria.maxArea(dto.maxArea());
        if (dto.amenities() != null) {
            for (String amenity : dto.amenities()) {
                criteria.addAmenity(amenity);
            }
        }
        criteria.locationText(dto.location());
        if (dto.location() != null && !dto.location().isBlank()) {
            criteria.locationRequested(true);
        }
        criteria.radiusKm(dto.radiusKm());
        criteria.sort(dto.sort());
        return criteria;
    }

    private String serializeCriteria(AiSearchCriteriaDto dto) {
        try {
            return jsonMapper.writeValueAsString(dto);
        } catch (Exception exception) {
            logger.debug("[AI-Search] Không serialize được tiêu chí: {}", exception.getMessage());
            return null;
        }
    }

    private void saveMessage(AiSearchConversation conversation, String role, String content,
            String criteriaJson, Integer resultCount) {
        saveMessage(conversation, role, content, criteriaJson, resultCount, null);
    }

    private void saveMessage(AiSearchConversation conversation, String role, String content,
            String criteriaJson, Integer resultCount, String snapshotJson) {
        AiSearchMessage message = new AiSearchMessage();
        message.setConversation(conversation);
        message.setRole(role);
        message.setContent(content);
        message.setCriteriaJson(criteriaJson);
        message.setResultCount(resultCount);
        message.setSnapshotJson(snapshotJson);
        messageRepository.save(message);
    }

    private String serializeSnapshot(AiRoomSearchResponse response) {
        try {
            return jsonMapper.writeValueAsString(response);
        } catch (Exception exception) {
            logger.warn("[AI-Search] Không lưu được ảnh chụp kết quả hội thoại: {}", exception.getMessage());
            return null;
        }
    }

    private int normalizePage(Integer page) {
        if (page == null || page < 0) {
            return 0;
        }
        return page;
    }

    private int normalizeSize(Integer size) {
        int resolved = size == null ? properties.defaultPageSize() : size;
        if (resolved < 1) {
            resolved = properties.defaultPageSize();
        }
        return Math.min(resolved, properties.maxPageSize());
    }

    private double round(double value, int scale) {
        return BigDecimal.valueOf(value).setScale(scale, RoundingMode.HALF_UP).doubleValue();
    }

    private double clamp(double value) {
        if (value < 0) {
            return 0.0;
        }
        return Math.min(value, 1.0);
    }

    private record LocationResolution(
            boolean requested, boolean resolved, String display, Double latitude, Double longitude,
            double[] bbox) {
    }

    /** Điểm cộng/trừ theo vị trí tương đối với hộp bao địa danh đã xác minh. */
    private record LocationMatch(double bonus, List<String> reasons) {
    }

    /**
     * So phòng với hộp bao địa danh (khi đã xác minh và người dùng không nêu bán kính):
     * nằm trong → cộng điểm; nằm ngoài → trừ điểm (vẫn hiển thị như gợi ý mở rộng).
     * Không có hộp bao / thiếu toạ độ → trung tính, không cộng trừ gì.
     */
    private LocationMatch matchLocationBox(double[] bbox, Hostel hostel) {
        if (bbox == null || hostel == null || hostel.getLatitude() == null
                || hostel.getLongitude() == null) {
            return new LocationMatch(0, List.of());
        }
        double lat = hostel.getLatitude().doubleValue();
        double lon = hostel.getLongitude().doubleValue();
        boolean inside = lat >= bbox[1] && lat <= bbox[3] && lon >= bbox[0] && lon <= bbox[2];
        if (inside) {
            return new LocationMatch(LOCATION_BOX_INSIDE_BONUS,
                    List.of("Nằm trong khu vực bạn tìm"));
        }
        return new LocationMatch(-LOCATION_BOX_OUTSIDE_PENALTY, List.of());
    }

    private record AmenityCatalog(
            Map<String, Long> idByCode, Map<Long, String> nameById, Map<String, String> nameByCode) {
    }

    private record ScoredPost(Post post, double semantic, Double distanceKm, double score,
            List<String> reasons) {
    }
}
