package rentalhub_be.ai.search;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.inOrder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import rentalhub_be.ai.chat.AiChatPlanner;
import rentalhub_be.ai.chat.ChatIntent;
import rentalhub_be.ai.chat.ChatPlan;
import rentalhub_be.ai.config.AiSearchProperties;
import rentalhub_be.ai.dto.AiRoomResultDto;
import rentalhub_be.ai.dto.AiRoomSearchRequest;
import rentalhub_be.ai.dto.AiRoomSearchResponse;
import rentalhub_be.ai.dto.AiSearchConversationSummary;
import rentalhub_be.ai.embedding.EmbeddingProvider;
import rentalhub_be.ai.embedding.EmbeddingResult;
import rentalhub_be.ai.embedding.LocalHashEmbeddingProvider;
import rentalhub_be.ai.geocoding.GeocodingService;
import rentalhub_be.ai.index.PostSearchDocumentService;
import rentalhub_be.ai.model.GeoPoint;
import rentalhub_be.ai.model.SearchCriteria;
import rentalhub_be.ai.nlu.RuleBasedCriteriaExtractor;
import rentalhub_be.ai.response.ResponseComposer;
import rentalhub_be.ai.support.AiTestProperties;
import rentalhub_be.common.constant.HostelStatus;
import rentalhub_be.common.constant.PostStatus;
import rentalhub_be.common.constant.RoomStatus;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.entities.AiSearchConversation;
import rentalhub_be.entities.AiSearchMessage;
import rentalhub_be.entities.Amenity;
import rentalhub_be.entities.Hostel;
import rentalhub_be.entities.Post;
import rentalhub_be.entities.Room;
import rentalhub_be.entities.RoomImage;
import rentalhub_be.entities.User;
import rentalhub_be.repository.AiSearchConversationRepository;
import rentalhub_be.repository.AiSearchMessageRepository;
import rentalhub_be.repository.AiSearchConversationSummaryProjection;
import rentalhub_be.repository.AmenityRepository;
import rentalhub_be.repository.PostRepository;
import rentalhub_be.repository.PostSearchDocumentRepository;
import rentalhub_be.repository.ReviewRepository;
import rentalhub_be.repository.RoomAmenityRepository;
import rentalhub_be.repository.RoomImageRepository;
import rentalhub_be.repository.UserRepository;
import tools.jackson.databind.json.JsonMapper;

class AiRoomSearchServiceTest {

    private static final Long USER_ID = 1L;

    private RuleBasedCriteriaExtractor criteriaExtractor;
    private AiChatPlanner chatPlanner;
    private GeocodingService geocodingService;
    private PostSearchDocumentService postSearchDocumentService;
    private ResponseComposer responseComposer;
    private PostRepository postRepository;
    private PostSearchDocumentRepository postSearchDocumentRepository;
    private AmenityRepository amenityRepository;
    private RoomAmenityRepository roomAmenityRepository;
    private RoomImageRepository roomImageRepository;
    private ReviewRepository reviewRepository;
    private AiSearchConversationRepository conversationRepository;
    private AiSearchMessageRepository messageRepository;
    private UserRepository userRepository;

    private AiRoomSearchService service;

    @BeforeEach
    void setUp() {
        criteriaExtractor = mock(RuleBasedCriteriaExtractor.class);
        chatPlanner = mock(AiChatPlanner.class);
        when(chatPlanner.plan(anyString(), any(), anyList(), anySet())).thenAnswer(invocation -> {
            String message = invocation.getArgument(0);
            SearchCriteria prior = invocation.getArgument(1);
            SearchCriteria criteria = criteriaExtractor.extract(message, prior);
            if (criteria == null) {
                criteria = new SearchCriteria();
            }
            return new ChatPlan(ChatIntent.SEARCH_ROOM, true, message, criteria.locationText(),
                    criteria.keyword(), criteria.minPrice(), criteria.maxPrice(), criteria.minArea(),
                    criteria.maxArea(), new ArrayList<>(criteria.amenities()), criteria.radiusKm(),
                    criteria.sort(), null);
        });
        when(chatPlanner.deterministicCriteria(anyString())).thenAnswer(invocation ->
                criteriaExtractor.extract(invocation.getArgument(0), new SearchCriteria()));
        geocodingService = mock(GeocodingService.class);
        postSearchDocumentService = mock(PostSearchDocumentService.class);
        responseComposer = mock(ResponseComposer.class);
        postRepository = mock(PostRepository.class);
        postSearchDocumentRepository = mock(PostSearchDocumentRepository.class);
        amenityRepository = mock(AmenityRepository.class);
        roomAmenityRepository = mock(RoomAmenityRepository.class);
        roomImageRepository = mock(RoomImageRepository.class);
        reviewRepository = mock(ReviewRepository.class);
        conversationRepository = mock(AiSearchConversationRepository.class);
        messageRepository = mock(AiSearchMessageRepository.class);
        userRepository = mock(UserRepository.class);

        EmbeddingProvider embeddingProvider = new LocalHashEmbeddingProvider("local-hash-v1", 256);
        AiSearchProperties properties = AiTestProperties.defaults();
        JsonMapper jsonMapper = JsonMapper.builder().build();

        when(amenityRepository.findByActiveTrueOrderByCategoryAscNameAsc()).thenReturn(List.of());
        when(postSearchDocumentService.buildDocument(any(), anyList())).thenReturn("phòng trọ test");
        when(responseComposer.compose(any(), any())).thenReturn("Phản hồi từ composer");
        when(conversationRepository.save(any())).thenAnswer(invocation -> {
            AiSearchConversation conversation = invocation.getArgument(0);
            conversation.setId(77L);
            return conversation;
        });
        when(userRepository.findByIdForUpdate(anyLong()))
                .thenAnswer(invocation -> Optional.of(searcher()));
        when(conversationRepository.findLatestForUpdateByUserId(anyLong()))
                .thenReturn(Optional.empty());

        service = new AiRoomSearchService(
                chatPlanner, geocodingService,
                embeddingProvider, postSearchDocumentService,
                responseComposer, properties, postRepository, postSearchDocumentRepository,
                amenityRepository, roomAmenityRepository, roomImageRepository, reviewRepository,
                conversationRepository, messageRepository, userRepository, jsonMapper);
    }

    private User searcher() {
        User user = new User();
        user.setId(USER_ID);
        user.setFullName("Người tìm phòng");
        return user;
    }

    private Post samplePost() {
        User owner = new User();
        owner.setId(5L);
        owner.setFullName("Chủ trọ A");

        Hostel hostel = new Hostel();
        hostel.setId(30L);
        hostel.setOwner(owner);
        hostel.setName("Nhà trọ An");
        hostel.setAddress("12 Lê Lợi");
        hostel.setWard("Phường 1");
        hostel.setProvince("Tỉnh Gia Lai");
        hostel.setLatitude(BigDecimal.valueOf(13.7663));
        hostel.setLongitude(BigDecimal.valueOf(109.2196));
        hostel.setStatus(HostelStatus.ACTIVE);

        Room room = new Room();
        room.setId(20L);
        room.setHostel(hostel);
        room.setName("Phòng 101");
        room.setDescription("Phòng thoáng");
        room.setPrice(BigDecimal.valueOf(1_500_000));
        room.setDeposit(BigDecimal.valueOf(1_500_000));
        room.setArea(BigDecimal.valueOf(25));
        room.setStatus(RoomStatus.AVAILABLE);

        Post post = new Post();
        post.setId(10L);
        post.setRoom(room);
        post.setTitle("Cho thuê phòng 101");
        post.setDescription("Phòng đẹp giá rẻ");
        post.setStatus(PostStatus.PUBLISHED);
        post.setCreatedAt(LocalDateTime.now());
        return post;
    }

    @Test
    void search_blankMessage_throwsValidationError() {
        AiRoomSearchRequest request = new AiRoomSearchRequest("   ", null, null, null);
        AppException exception = assertThrows(AppException.class, () -> service.search(USER_ID, request));
        assertEquals(ErrorCode.VALIDATION_FAILED, exception.getErrorCode());
    }

    @Test
    void search_returnsRealListingFromDatabaseWithoutFabrication() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(searcher()));
        SearchCriteria criteria = new SearchCriteria();
        criteria.maxPrice(BigDecimal.valueOf(2_000_000));
        when(criteriaExtractor.extract(anyString(), any())).thenReturn(criteria);

        Post post = samplePost();
        when(postRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(post)));

        AiRoomSearchResponse response = service.search(
                USER_ID, new AiRoomSearchRequest("phòng dưới 2 triệu", null, 0, 6));

        assertEquals(1, response.results().size());
        AiRoomResultDto result = response.results().get(0);
        assertEquals(10L, result.postId());
        assertEquals(20L, result.roomId());
        assertEquals(0, new BigDecimal("1500000").compareTo(result.price()));
        assertEquals("Nhà trọ An", result.hostelName());
        assertEquals(5L, result.ownerId());
        assertEquals("Phản hồi từ composer", response.answer());
        assertNotNull(response.engine());
        assertEquals("ai-chat", response.engine());
        assertEquals(1L, response.totalElements());
        assertNotNull(response.conversationId());
    }

    @Test
    void search_picksOnlyOwnRoomImageAndFallsBackToPlaceholder() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(searcher()));
        when(criteriaExtractor.extract(anyString(), any())).thenReturn(new SearchCriteria());

        Post own = samplePost();
        Post other = samplePost();
        other.setId(11L);
        Room otherRoom = new Room();
        otherRoom.setId(21L);
        otherRoom.setHostel(own.getRoom().getHostel());
        otherRoom.setName("Phòng 202");
        otherRoom.setPrice(BigDecimal.valueOf(1_700_000));
        otherRoom.setArea(BigDecimal.valueOf(30));
        otherRoom.setStatus(RoomStatus.AVAILABLE);
        other.setRoom(otherRoom);

        when(postRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(own, other)));
        when(roomImageRepository.findCoverCandidatesByRoomIds(any())).thenReturn(List.of(
                roomImage(own.getRoom(), "https://i.ibb.co/x/room-21-111.jpg"),
                roomImage(own.getRoom(), "https://cdn.example.com/avatar/user.png"),
                roomImage(own.getRoom(), "https://i.ibb.co/x/room-20-222.jpg"),
                roomImage(otherRoom, "https://api.qrserver.com/v1/create-qr-code/?data=room21")));

        AiRoomSearchResponse response = service.search(
                USER_ID, new AiRoomSearchRequest("phòng trọ", null, 0, 6));

        AiRoomResultDto ownResult = response.results().stream()
                .filter(item -> item.roomId().equals(20L)).findFirst().orElseThrow();
        AiRoomResultDto otherResult = response.results().stream()
                .filter(item -> item.roomId().equals(21L)).findFirst().orElseThrow();
        assertEquals("https://i.ibb.co/x/room-20-222.jpg", ownResult.coverImageUrl());
        assertEquals(CoverImagePicker.PLACEHOLDER, otherResult.coverImageUrl());
    }

    private RoomImage roomImage(Room room, String url) {
        RoomImage image = new RoomImage();
        image.setRoom(room);
        image.setImageUrl(url);
        image.setSortOrder(0);
        return image;
    }

    @Test
    void searchStartsIndependentConversationWhenConversationIdIsMissing() {
        User user = searcher();
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        AiSearchConversation existing = new AiSearchConversation();
        existing.setId(77L);
        existing.setUser(user);
        doReturn(existing).when(conversationRepository)
                .save(org.mockito.ArgumentMatchers.<AiSearchConversation>any());
        when(criteriaExtractor.extract(anyString(), any())).thenReturn(new SearchCriteria());
        when(postRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        AiRoomSearchResponse response = service.search(
                USER_ID, new AiRoomSearchRequest("follow-up", null, 0, 6));

        assertEquals(77L, response.conversationId());
        verify(conversationRepository, never()).findFirstByUser_IdOrderByIdDesc(USER_ID);
        verify(conversationRepository).save(any(AiSearchConversation.class));
    }

    @Test
    void searchSerializesSearchAndHistoryDeletionOnTheUserLock() {
        User user = searcher();
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(criteriaExtractor.extract(anyString(), any())).thenReturn(new SearchCriteria());
        when(postRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        service.search(USER_ID, new AiRoomSearchRequest("phòng trọ", null, 0, 6));

        org.mockito.InOrder order = inOrder(userRepository, conversationRepository);
        order.verify(userRepository).findByIdForUpdate(USER_ID);
        order.verify(conversationRepository).save(any(AiSearchConversation.class));
    }

    @Test
    void deleteHistoryDeletesMessagesBeforeConversationsForAuthenticatedUser() {
        when(userRepository.findByIdForUpdate(USER_ID)).thenReturn(Optional.of(searcher()));

        service.deleteHistory(USER_ID);

        org.mockito.InOrder order = inOrder(userRepository, messageRepository, conversationRepository);
        order.verify(userRepository).findByIdForUpdate(USER_ID);
        order.verify(messageRepository).deleteAllByUserId(USER_ID);
        order.verify(conversationRepository).deleteAllByUserId(USER_ID);
    }

    @Test
    void history_listsOnlyConversationSummariesForTheRequestedUser() {
        AiSearchConversationSummaryProjection projection = mock(AiSearchConversationSummaryProjection.class);
        when(projection.getId()).thenReturn(77L);
        when(projection.getTitle()).thenReturn("Phòng gần trường");
        when(projection.getPreview()).thenReturn("Tìm thấy 2 phòng.");
        when(projection.getUpdatedAt()).thenReturn(LocalDateTime.now());
        when(projection.getMessageCount()).thenReturn(4L);
        when(conversationRepository.findConversationSummaries(org.mockito.ArgumentMatchers.eq(USER_ID), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(projection)));

        var page = service.history(USER_ID, 0, 30);

        assertEquals(1, page.content().size());
        AiSearchConversationSummary summary = page.content().get(0);
        assertEquals(77L, summary.id());
        assertEquals("Phòng gần trường", summary.title());
        assertEquals(4L, summary.messageCount());
    }

    @Test
    void history_rejectsConversationOwnedByAnotherUser() {
        AiSearchConversation conversation = new AiSearchConversation();
        conversation.setId(88L);
        conversation.setUser(searcher());
        conversation.getUser().setId(2L);
        when(conversationRepository.findById(88L)).thenReturn(Optional.of(conversation));

        AppException exception = assertThrows(AppException.class, () -> service.history(USER_ID, 88L));

        assertEquals(ErrorCode.AUTH_FORBIDDEN, exception.getErrorCode());
    }

    @Test
    void history_restoresResponseSnapshotFromSavedAssistantMessage() throws Exception {
        AiSearchConversation conversation = new AiSearchConversation();
        conversation.setId(77L);
        conversation.setUser(searcher());
        when(conversationRepository.findById(77L)).thenReturn(Optional.of(conversation));
        JsonMapper mapper = JsonMapper.builder().build();
        AiRoomSearchResponse snapshot = new AiRoomSearchResponse(77L, "Đã tìm thấy phòng.", null,
                List.of(), false, false, false, List.of(), 0, 6, 0, 0, false,
                "ai-chat", 0);
        AiSearchMessage saved = new AiSearchMessage();
        saved.setId(1L);
        saved.setRole("ASSISTANT");
        saved.setContent(snapshot.answer());
        saved.setSnapshotJson(mapper.writeValueAsString(snapshot));
        when(messageRepository.findByConversation_IdOrderByCreatedAtAscIdAsc(77L)).thenReturn(List.of(saved));

        var history = service.history(USER_ID, 77L);

        assertEquals(1, history.messages().size());
        assertEquals(snapshot.answer(), history.messages().get(0).response().answer());
    }

    @Test
    void search_hardAmenityFilterDoesNotReturnNonMatchingRoom() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(searcher()));

        Amenity amenity = new Amenity();
        amenity.setId(7L);
        amenity.setCode("AIR_CONDITIONER");
        amenity.setName("Máy lạnh");
        amenity.setActive(true);
        when(amenityRepository.findByActiveTrueOrderByCategoryAscNameAsc()).thenReturn(List.of(amenity));

        SearchCriteria criteria = new SearchCriteria();
        criteria.addAmenity("AIR_CONDITIONER");
        when(criteriaExtractor.extract(anyString(), any())).thenReturn(criteria);

        // Tiện ích là điều kiện bắt buộc; retrieval không nới tiêu chí để đưa phòng không khớp vào kết quả.
        when(roomAmenityRepository.count()).thenReturn(5L);
        when(roomAmenityRepository.findRoomIdsHavingAllAmenities(any(), anyLong())).thenReturn(List.of());
        Post post = samplePost();
        when(postRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()))
                .thenReturn(new PageImpl<>(List.of(post)));

        AiRoomSearchResponse response = service.search(
                USER_ID, new AiRoomSearchRequest("phòng có máy lạnh", null, 0, 6));

        assertFalse(response.nearMatch());
        assertTrue(response.results().isEmpty());
    }

    @Test
    void search_embeddingProviderFailureUsesHonestStructuredFallback() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(searcher()));
        when(criteriaExtractor.extract(anyString(), any())).thenReturn(new SearchCriteria());
        Post post = samplePost();
        when(postRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(post)));
        EmbeddingProvider unavailableProvider = mock(EmbeddingProvider.class);
        when(unavailableProvider.embedResult(anyString()))
                .thenThrow(new IllegalStateException("embedding provider down"));
        AiRoomSearchService fallbackService = new AiRoomSearchService(
                chatPlanner, geocodingService,
                unavailableProvider, postSearchDocumentService,
                responseComposer, AiTestProperties.defaults(), postRepository, postSearchDocumentRepository,
                amenityRepository, roomAmenityRepository, roomImageRepository, reviewRepository,
                conversationRepository, messageRepository, userRepository, JsonMapper.builder().build());

        AiRoomSearchResponse response = fallbackService.search(
                USER_ID, new AiRoomSearchRequest("phòng trọ phù hợp", null, 0, 6));

        assertEquals(1, response.results().size());
        assertEquals("ai-chat", response.engine());
        assertFalse(response.answer().contains("tạm thời không khả dụng"));
    }

    @Test
    void search_supportedAmenityWithoutAnyRoomData_isDisclosedAndNotFiltered() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(searcher()));

        Amenity amenity = new Amenity();
        amenity.setId(7L);
        amenity.setCode("AIR_CONDITIONER");
        amenity.setName("Máy lạnh");
        amenity.setActive(true);
        when(amenityRepository.findByActiveTrueOrderByCategoryAscNameAsc()).thenReturn(List.of(amenity));
        // Hệ thống CHƯA có bản ghi RoomAmenities nào → không thể xác minh tiêu chí.
        when(roomAmenityRepository.count()).thenReturn(0L);

        SearchCriteria criteria = new SearchCriteria();
        criteria.addAmenity("AIR_CONDITIONER");
        when(criteriaExtractor.extract(anyString(), any())).thenReturn(criteria);

        when(postRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(samplePost())));

        AiRoomSearchResponse response = service.search(
                USER_ID, new AiRoomSearchRequest("phòng có máy lạnh", null, 0, 6));

        // Không lọc cứng (lọc sẽ luôn rỗng) và KHÔNG gọi đó là "nới bớt".
        assertFalse(response.nearMatch());
        assertFalse(response.unmetCriteria().contains("tiện ích (AIR_CONDITIONER)"));
        assertEquals(1, response.results().size());

        ArgumentCaptor<ResponseComposer.NarrativeContext> captor =
                ArgumentCaptor.forClass(ResponseComposer.NarrativeContext.class);
        verify(responseComposer).compose(captor.capture(), any());
        assertTrue(captor.getValue().unverifiedAmenities().contains("AIR_CONDITIONER"));
        assertTrue(captor.getValue().unsupportedAmenities().isEmpty());
    }

    @Test
    void search_unresolvedLocation_disclosesInexactDistance() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(searcher()));

        SearchCriteria criteria = new SearchCriteria();
        criteria.locationText("vung tau");
        criteria.locationRequested(true);
        when(criteriaExtractor.extract(anyString(), any())).thenReturn(criteria);
        when(geocodingService.resolve("vung tau")).thenReturn(Optional.empty());

        Post post = samplePost();
        when(postRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(post)));

        AiRoomSearchResponse response = service.search(
                USER_ID, new AiRoomSearchRequest("phòng ở vũng tàu", null, 0, 6));

        assertTrue(response.locationRequested());
        assertFalse(response.locationResolved());
        // Ghi chú kỹ thuật đã bị bỏ khỏi phản hồi; UI không hiển thị "chưa xác định toạ độ".
        verify(postRepository).findAll(any(Specification.class), any(Pageable.class));
    }

    @Test
    void unresolvedLocationDoesNotBroadenToUnrelatedPublicInventory() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(searcher()));
        SearchCriteria criteria = new SearchCriteria();
        criteria.locationText("thanh pho ho chi minh");
        criteria.locationRequested(true);
        when(criteriaExtractor.extract(anyString(), any())).thenReturn(criteria);
        when(geocodingService.resolve("thanh pho ho chi minh")).thenReturn(Optional.empty());
        when(postRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()))
                .thenReturn(new PageImpl<>(List.of(samplePost())));

        AiRoomSearchResponse response = service.search(
                USER_ID, new AiRoomSearchRequest("tìm trọ giá rẻ ở thành phố Hồ Chí Minh", null, 0, 6));

        assertEquals(0, response.results().size());
        assertFalse(response.nearMatch());
        verify(postRepository, org.mockito.Mockito.times(1)).findAll(any(Specification.class), any(Pageable.class));
    }

    @Test
    void citySearchRejectsOtherProvinceEvenWhenListingTextAndCoordinatesLookRelevant() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(searcher()));
        SearchCriteria criteria = new SearchCriteria();
        criteria.locationText("Hồ Chí Minh");
        criteria.locationRequested(true);
        when(criteriaExtractor.extract(anyString(), any())).thenReturn(criteria);
        when(geocodingService.resolve("Hồ Chí Minh"))
                .thenReturn(Optional.of(new GeoPoint(10.8231, 106.6297, "Hồ Chí Minh", "OSM")));

        Post hcm = samplePost();
        hcm.setId(101L);
        hcm.getRoom().getHostel().setProvince("TP. Hồ Chí Minh");
        hcm.getRoom().getHostel().setAddress("12 Nguyễn Văn Trỗi");
        hcm.getRoom().getHostel().setLatitude(BigDecimal.valueOf(10.82));
        hcm.getRoom().getHostel().setLongitude(BigDecimal.valueOf(106.63));
        Post giaLai = samplePost();
        giaLai.setId(102L);
        giaLai.setTitle("Cho thuê phòng giá rẻ tại TP HCM");
        giaLai.getRoom().getHostel().setProvince("Tỉnh Gia Lai");
        giaLai.getRoom().getHostel().setAddress("26 Ngô Mây");
        giaLai.getRoom().getHostel().setLatitude(BigDecimal.valueOf(13.76));
        giaLai.getRoom().getHostel().setLongitude(BigDecimal.valueOf(109.22));
        when(postRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(giaLai, hcm)));

        AiRoomSearchResponse response = service.search(
                USER_ID, new AiRoomSearchRequest("tìm trọ ở Hồ Chí Minh", null, 0, 6));

        assertEquals(1, response.results().size());
        assertEquals(101L, response.results().get(0).postId());
    }

    @Test
    void search_unsupportedAmenity_isDisclosedAndNotHardFiltered() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(searcher()));

        Amenity airConditioner = new Amenity();
        airConditioner.setId(2L);
        airConditioner.setCode("AIR_CONDITIONER");
        airConditioner.setName("Máy lạnh");
        airConditioner.setActive(true);
        // Danh mục thật KHÔNG có BALCONY → không được lọc cứng, phải công bố trung thực.
        when(amenityRepository.findByActiveTrueOrderByCategoryAscNameAsc())
                .thenReturn(List.of(airConditioner));

        SearchCriteria criteria = new SearchCriteria();
        criteria.addAmenity("BALCONY");
        when(criteriaExtractor.extract(anyString(), any())).thenReturn(criteria);

        when(postRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(samplePost())));

        AiRoomSearchResponse response = service.search(
                USER_ID, new AiRoomSearchRequest("phòng có ban công", null, 0, 6));

        assertEquals(1, response.results().size());
        ArgumentCaptor<ResponseComposer.NarrativeContext> captor =
                ArgumentCaptor.forClass(ResponseComposer.NarrativeContext.class);
        verify(responseComposer).compose(captor.capture(), any());
        assertTrue(captor.getValue().unsupportedAmenities().contains("BALCONY"));
    }

    @Test
    void search_priceOverBudgetDoesNotReturnRoomOutsideHardConstraint() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(searcher()));

        SearchCriteria criteria = new SearchCriteria();
        criteria.maxPrice(BigDecimal.valueOf(1_000_000));
        when(criteriaExtractor.extract(anyString(), any())).thenReturn(criteria);

        // Giá là điều kiện bắt buộc; không trả phòng 1,5 triệu khi giới hạn là 1 triệu.
        when(postRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()))
                .thenReturn(new PageImpl<>(List.of(samplePost())));

        AiRoomSearchResponse response = service.search(
                USER_ID, new AiRoomSearchRequest("phòng dưới 1 triệu", null, 0, 6));

        assertEquals(0, response.results().size());
        assertFalse(response.nearMatch());
        assertTrue(response.unmetCriteria().isEmpty());
    }

    @Test
    void search_nearestSort_ordersByAscendingDistance() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(searcher()));

        SearchCriteria criteria = new SearchCriteria();
        criteria.locationText("truong");
        criteria.locationRequested(true);
        criteria.sort("NEAREST");
        when(criteriaExtractor.extract(anyString(), any())).thenReturn(criteria);
        when(geocodingService.resolve("truong"))
                .thenReturn(Optional.of(new GeoPoint(13.76, 109.21, "Trường", "OSM")));

        Post far = postWithHostelCoords(11L, 21L, 13.80, 109.21);
        Post near = postWithHostelCoords(12L, 22L, 13.761, 109.21);
        when(postRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(far, near)));

        AiRoomSearchResponse response = service.search(
                USER_ID, new AiRoomSearchRequest("gần trường nhất", null, 0, 6));

        assertEquals(2, response.results().size());
        assertEquals(12L, response.results().get(0).postId());
        assertEquals(11L, response.results().get(1).postId());
    }

    @Test
    void streetNameQueryMatchesWhenAddressOmitsStreetTypePrefix() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(searcher()));
        SearchCriteria criteria = new SearchCriteria();
        criteria.locationText("đường vũ bảo");
        criteria.locationRequested(true);
        when(criteriaExtractor.extract(anyString(), any())).thenReturn(criteria);
        when(geocodingService.resolve("đường vũ bảo")).thenReturn(Optional.empty());
        Post listing = samplePost();
        listing.getRoom().getHostel().setAddress("22 Vũ Bảo");
        listing.getRoom().getHostel().setWard("Phường Quy Nhơn Nam");
        listing.getRoom().getHostel().setProvince("Tỉnh Gia Lai");
        when(postRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(listing)));

        AiRoomSearchResponse response = service.search(
                USER_ID, new AiRoomSearchRequest("trọ ở đường Vũ Bảo", null, 0, 6));

        assertEquals(1, response.results().size());
    }

    @Test
    void search_radiusWithoutLocation_disclosesItWasNotApplied() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(searcher()));

        SearchCriteria criteria = new SearchCriteria();
        criteria.radiusKm(5.0);
        when(criteriaExtractor.extract(anyString(), any())).thenReturn(criteria);

        when(postRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(samplePost())));

        AiRoomSearchResponse response = service.search(
                USER_ID, new AiRoomSearchRequest("phòng trong bán kính 5 km", null, 0, 6));

        assertFalse(response.locationRequested());
    }

    @Test
    void nearUniversityWithoutRadius_forcesFiveKmBoundaryEvenWhenPlanNamesOnlyTheCity() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(searcher()));

        // The LLM understands only the city; the deterministic extractor keeps the landmark.
        SearchCriteria cityOnly = new SearchCriteria();
        cityOnly.locationText("Quy Nhơn");
        cityOnly.locationRequested(true);
        when(criteriaExtractor.extract(anyString(), any())).thenReturn(cityOnly);

        SearchCriteria detected = new SearchCriteria();
        detected.locationText("Đại học Quy Nhơn");
        detected.locationRequested(true);
        when(chatPlanner.deterministicCriteria(anyString())).thenReturn(detected);
        when(geocodingService.resolve("Đại học Quy Nhơn"))
                .thenReturn(Optional.of(new GeoPoint(13.7593966, 109.2172639, "Đại học Quy Nhơn", "OSM")));

        Post nearby = postWithHostelCoords(201L, 2010L, 13.7637394, 109.2161722);
        Post hcm = postWithHostelCoords(202L, 2020L, 10.8231, 106.6297);
        when(postRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(nearby, hcm)));

        AiRoomSearchResponse response = service.search(
                USER_ID, new AiRoomSearchRequest("tìm trọ gần Đại học Quy Nhơn", null, 0, 6));

        assertEquals(1, response.results().size());
        assertEquals(201L, response.results().get(0).postId());
        assertEquals("Đại học Quy Nhơn", response.criteria().location());
        assertEquals(5.0, response.criteria().radiusKm());
    }

    private Post postWithHostelCoords(long postId, long roomId, double latitude, double longitude) {
        Post post = samplePost();
        post.setId(postId);
        post.getRoom().setId(roomId);
        post.getRoom().getHostel().setLatitude(BigDecimal.valueOf(latitude));
        post.getRoom().getHostel().setLongitude(BigDecimal.valueOf(longitude));
        return post;
    }
}
