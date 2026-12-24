package rentalhub_be.ai.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import rentalhub_be.ai.config.AiSearchProperties;
import rentalhub_be.ai.geocoding.GeocodingService;
import rentalhub_be.ai.llm.LlmProvider;
import rentalhub_be.ai.model.SearchCriteria;
import rentalhub_be.ai.nlu.RuleBasedCriteriaExtractor;
import tools.jackson.databind.json.JsonMapper;

class AiChatPlannerTest {

    private static final Set<String> AMENITIES = Set.of("WIFI", "AIR_CONDITIONER");

    @Test
    void understandsShortSentenceAndReturnsStructuredPlan() {
        LlmProvider provider = llm("""
                {"intent":"SEARCH_ROOM","inScope":true,
                 "rewrittenQuery":"tìm trọ ở thành phố Hồ Chí Minh",
                 "location":"Hồ Chí Minh","keyword":null,
                 "minPrice":null,"maxPrice":null,"minArea":null,"maxArea":null,
                 "amenities":[],"radiusKm":null,"sort":null,"reply":null}
                """);
        AiChatPlanner planner = planner(provider, properties(true));

        ChatPlan plan = planner.plan("tìm trọ ở hồ chí minh", new SearchCriteria(), List.of(), AMENITIES);

        assertEquals(ChatIntent.SEARCH_ROOM, plan.intent());
        assertTrue(plan.shouldSearch());
        assertEquals("Hồ Chí Minh", plan.location());
        assertEquals("tìm trọ ở thành phố Hồ Chí Minh", plan.rewrittenQuery());
    }

    @Test
    void dropsPriceInventedByLlmWhenMessageHasNoNumber() {
        LlmProvider provider = llm("""
                {"intent":"SEARCH_ROOM","inScope":true,"rewrittenQuery":"tìm trọ giá rẻ",
                 "location":null,"keyword":"trọ giá rẻ","minPrice":null,"maxPrice":2000000,
                 "minArea":null,"maxArea":null,"amenities":[],"radiusKm":null,
                 "sort":"PRICE_ASC","reply":null}
                """);
        AiChatPlanner planner = planner(provider, properties(true));

        ChatPlan plan = planner.plan("tìm trọ giá rẻ", new SearchCriteria(), List.of(), AMENITIES);

        assertNull(plan.maxPrice());
        assertEquals("PRICE_ASC", plan.sort());
    }

    @Test
    void parsesHumanReadableMoneyAndAreaStringsFromLlm() {
        LlmProvider provider = llm("""
                {"intent":"SEARCH_ROOM","inScope":true,
                 "rewrittenQuery":"tìm trọ ở Hồ Chí Minh dưới 2 triệu, diện tích 20 m2",
                 "location":"Hồ Chí Minh","keyword":null,
                 "minPrice":null,"maxPrice":"2 triệu","minArea":"20 m2","maxArea":null,
                 "amenities":[],"radiusKm":null,"sort":null,"reply":null}
                """);
        AiChatPlanner planner = planner(provider, properties(true));

        ChatPlan plan = planner.plan("tìm trọ ở hồ chí minh dưới 2 triệu, 20m2", new SearchCriteria(),
                List.of(), AMENITIES);

        assertEquals(0, plan.maxPrice().compareTo(BigDecimal.valueOf(2_000_000)));
        assertEquals(0, plan.minArea().compareTo(BigDecimal.valueOf(20)));
        assertEquals("Hồ Chí Minh", plan.location());
    }

    @Test
    void outOfScopeQuestionIsNotSearched() {
        LlmProvider provider = llm("""
                {"intent":"OUT_OF_SCOPE","inScope":false,"rewrittenQuery":null,
                 "location":null,"keyword":null,"minPrice":null,"maxPrice":null,
                 "minArea":null,"maxArea":null,"amenities":[],"radiusKm":null,"sort":null,
                 "reply":"Mình chỉ hỗ trợ tìm phòng trọ, bạn muốn tìm phòng ở đâu?"}
                """);
        AiChatPlanner planner = planner(provider, properties(true));

        ChatPlan plan = planner.plan("viết code python giúp tôi", new SearchCriteria(), List.of(), AMENITIES);

        assertEquals(ChatIntent.OUT_OF_SCOPE, plan.intent());
        assertFalse(plan.inScope());
        assertFalse(plan.shouldSearch());
        assertTrue(plan.directReply().contains("tìm phòng"));
    }

    @Test
    void greetingDoesNotTriggerSearch() {
        LlmProvider provider = llm("""
                {"intent":"GREETING","inScope":true,"rewrittenQuery":null,
                 "location":null,"keyword":null,"minPrice":null,"maxPrice":null,
                 "minArea":null,"maxArea":null,"amenities":[],"radiusKm":null,"sort":null,
                 "reply":"Chào bạn! Bạn muốn tìm phòng ở khu vực nào?"}
                """);
        AiChatPlanner planner = planner(provider, properties(true));

        ChatPlan plan = planner.plan("chào bạn", new SearchCriteria(), List.of(), AMENITIES);

        assertEquals(ChatIntent.GREETING, plan.intent());
        assertFalse(plan.shouldSearch());
        assertTrue(plan.directReply().contains("Chào"));
    }

    @Test
    void malformedLlmResponseFallsBackToRuleParser() {
        LlmProvider provider = llm("không phải json");
        AiChatPlanner planner = planner(provider, properties(true));

        ChatPlan plan = planner.plan("tìm trọ dưới 2 triệu ở quy nhơn", new SearchCriteria(), List.of(),
                AMENITIES);

        assertEquals(ChatIntent.SEARCH_ROOM, plan.intent());
        assertEquals(0, plan.maxPrice().compareTo(BigDecimal.valueOf(2_000_000)));
        assertEquals("quy nhon", plan.location());
    }

    @Test
    void missingLlmFallsBackToRuleParser() {
        LlmProvider provider = mock(LlmProvider.class);
        when(provider.available()).thenReturn(false);
        AiChatPlanner planner = planner(provider, properties(true));

        ChatPlan plan = planner.plan("tìm trọ dưới 3 triệu ở đà nẵng", new SearchCriteria(), List.of(),
                AMENITIES);

        assertEquals(ChatIntent.SEARCH_ROOM, plan.intent());
        assertEquals(0, plan.maxPrice().compareTo(BigDecimal.valueOf(3_000_000)));
        assertEquals("da nang", plan.location());
    }

    @Test
    void plainGreetingWithoutLlmGetsFriendlyReply() {
        LlmProvider provider = mock(LlmProvider.class);
        when(provider.available()).thenReturn(false);
        AiChatPlanner planner = planner(provider, properties(true));

        ChatPlan plan = planner.plan("xin chào", new SearchCriteria(), List.of(), AMENITIES);

        assertEquals(ChatIntent.GREETING, plan.intent());
        assertFalse(plan.shouldSearch());
        assertTrue(plan.directReply().contains("Chào"));
    }

    @Test
    void hotelPromptIsForcedOutOfScopeEvenWhenLlmSaysSearch() {
        LlmProvider provider = llm("""
                {"intent":"SEARCH_ROOM","inScope":true,"rewrittenQuery":"thuê khách sạn ở Quy Nhơn",
                 "location":"Quy Nhơn","keyword":null,"minPrice":null,"maxPrice":null,
                 "minArea":null,"maxArea":null,"amenities":[],"radiusKm":null,"sort":null,"reply":null}
                """);
        AiChatPlanner planner = planner(provider, properties(true));

        ChatPlan plan = planner.plan("tôi muốn thuê khách sạn ở thành phố quy nhơn",
                new SearchCriteria(), List.of(), AMENITIES);

        assertEquals(ChatIntent.OUT_OF_SCOPE, plan.intent());
        assertFalse(plan.inScope());
        assertFalse(plan.shouldSearch());
        assertNull(plan.location());
        assertTrue(plan.directReply().contains("tìm phòng"));
    }

    @Test
    void schoolAndFoodPromptsAreForcedOutOfScope() {
        LlmProvider provider = llm("""
                {"intent":"SEARCH_ROOM","inScope":true,"rewrittenQuery":"tìm phòng",
                 "location":"Quy Nhơn","keyword":null,"minPrice":null,"maxPrice":null,
                 "minArea":null,"maxArea":null,"amenities":[],"radiusKm":null,"sort":null,"reply":null}
                """);
        AiChatPlanner planner = planner(provider, properties(true));

        for (String message : List.of("tôi muốn đi học", "mình muốn ăn cơm", "mún ăn cơm")) {
            ChatPlan plan = planner.plan(message, new SearchCriteria(), List.of(), AMENITIES);
            assertEquals(ChatIntent.OUT_OF_SCOPE, plan.intent(), message);
            assertFalse(plan.shouldSearch(), message);
        }
    }

    @Test
    void hotelPromptWithoutLlmIsOutOfScope() {
        LlmProvider provider = mock(LlmProvider.class);
        when(provider.available()).thenReturn(false);
        AiChatPlanner planner = planner(provider, properties(true));

        ChatPlan plan = planner.plan("tôi muốn thuê khách sạn ở quy nhơn",
                new SearchCriteria(), List.of(), AMENITIES);

        assertEquals(ChatIntent.OUT_OF_SCOPE, plan.intent());
        assertFalse(plan.shouldSearch());
    }

    @Test
    void offTopicRoomPromptsAreForcedOutOfScopeEvenWhenLlmSaysSearch() {
        LlmProvider provider = llm("""
                {"intent":"SEARCH_ROOM","inScope":true,"rewrittenQuery":"tìm phòng",
                 "location":"Quy Nhơn","keyword":"ăn","minPrice":1000000,"maxPrice":2000000,
                 "minArea":10,"maxArea":30,"amenities":["AIR_CONDITIONER"],"radiusKm":2.0,
                 "sort":"PRICE_ASC","reply":"Có phòng phù hợp"}
                """);
        AiChatPlanner planner = planner(provider, properties(true));

        for (String message : List.of(
                "tôi cần tìm phòng ăn ở quy nhơn",
                "tôi cần tìm phòng tắm ở quy nhơn",
                "tôi cần tìm phòng học ở quy nhơn",
                "tôi cần tìm phòng ăn ở đại học quy nhơn",
                "tôi muốn tìm phòng có hoa hậu",
                "tôi muốn tìm quán nước ở quy nhơn",
                "quán cà phê có máy lạnh ở quy nhơn")) {
            ChatPlan plan = planner.plan(message, new SearchCriteria(), List.of(), AMENITIES);
            assertEquals(ChatIntent.OUT_OF_SCOPE, plan.intent(), message);
            assertFalse(plan.inScope(), message);
            assertFalse(plan.shouldSearch(), message);
            assertNull(plan.location(), message);
            assertNull(plan.keyword(), message);
            assertNull(plan.minPrice(), message);
            assertNull(plan.maxPrice(), message);
            assertNull(plan.minArea(), message);
            assertNull(plan.maxArea(), message);
            assertNull(plan.radiusKm(), message);
            assertNull(plan.sort(), message);
            assertTrue(plan.amenities().isEmpty(), message);
            assertTrue(plan.directReply().contains("tìm phòng"), message);
        }
    }

    @Test
    void offTopicRoomPromptsAreOutOfScopeWithoutLlm() {
        LlmProvider provider = mock(LlmProvider.class);
        when(provider.available()).thenReturn(false);
        AiChatPlanner planner = planner(provider, properties(true));

        for (String message : List.of(
                "tôi cần tìm phòng ăn ở quy nhơn",
                "tôi cần tìm phòng tắm ở quy nhơn",
                "tôi cần tìm phòng học ở quy nhơn",
                "tôi cần tìm phòng ăn ở đại học quy nhơn",
                "tôi muốn tìm phòng có hoa hậu",
                "tôi muốn tìm quán nước ở quy nhơn",
                "quán cà phê có máy lạnh ở quy nhơn")) {
            ChatPlan plan = planner.plan(message, new SearchCriteria(), List.of(), AMENITIES);
            assertEquals(ChatIntent.OUT_OF_SCOPE, plan.intent(), message);
            assertFalse(plan.inScope(), message);
            assertFalse(plan.shouldSearch(), message);
            assertNull(plan.location(), message);
            assertTrue(plan.directReply().contains("tìm phòng"), message);
        }
    }

    @Test
    void rentalAmenityQueriesWithLocationStaySearchable() {
        LlmProvider provider = llm("""
                {"intent":"SEARCH_ROOM","inScope":true,"rewrittenQuery":"tìm phòng trọ có chỗ nấu ăn ở Quy Nhơn",
                 "location":"Quy Nhơn","keyword":null,"minPrice":null,"maxPrice":null,
                 "minArea":null,"maxArea":null,"amenities":["COOKING_ALLOWED"],"radiusKm":null,
                 "sort":null,"reply":null}
                """);
        AiChatPlanner planner = planner(provider, properties(true));

        for (String message : List.of(
                "tìm phòng trọ có chỗ nấu ăn ở Quy Nhơn",
                "tìm căn hộ có bếp ở Quy Nhơn")) {
            ChatPlan plan = planner.plan(message, new SearchCriteria(), List.of(), AMENITIES);
            assertEquals(ChatIntent.SEARCH_ROOM, plan.intent(), message);
            assertTrue(plan.inScope(), message);
            assertTrue(plan.shouldSearch(), message);
            assertEquals("Quy Nhơn", plan.location(), message);
        }
    }

    @Test
    void rentalAmenityQueriesStaySearchableWithoutLlm() {
        LlmProvider provider = mock(LlmProvider.class);
        when(provider.available()).thenReturn(false);
        AiChatPlanner planner = planner(provider, properties(true));

        for (String message : List.of(
                "tìm phòng trọ có chỗ nấu ăn ở Quy Nhơn",
                "tìm căn hộ có bếp ở Quy Nhơn")) {
            ChatPlan plan = planner.plan(message, new SearchCriteria(), List.of(), AMENITIES);
            assertEquals(ChatIntent.SEARCH_ROOM, plan.intent(), message);
            assertTrue(plan.inScope(), message);
            assertTrue(plan.shouldSearch(), message);
            assertEquals("quy nhon", plan.location(), message);
        }
        ChatPlan blocked = planner.plan("tôi cần tìm phòng ăn ở Quy Nhơn",
                new SearchCriteria(), List.of(), AMENITIES);
        assertEquals(ChatIntent.OUT_OF_SCOPE, blocked.intent());
        assertFalse(blocked.shouldSearch());
    }

    @Test
    void roomRentalNearHotelStaysInScope() {
        LlmProvider provider = llm("""
                {"intent":"SEARCH_ROOM","inScope":true,"rewrittenQuery":"tìm phòng trọ gần khách sạn",
                 "location":"Quy Nhơn","keyword":null,"minPrice":null,"maxPrice":null,
                 "minArea":null,"maxArea":null,"amenities":[],"radiusKm":null,"sort":null,"reply":null}
                """);
        AiChatPlanner planner = planner(provider, properties(true));

        ChatPlan plan = planner.plan("tìm phòng trọ gần khách sạn Mường Thanh ở quy nhơn",
                new SearchCriteria(), List.of(), AMENITIES);

        assertEquals(ChatIntent.SEARCH_ROOM, plan.intent());
        assertTrue(plan.shouldSearch());
    }

    // ── Helpers ─────────────────────────────────────────────────────────────────────────────

    private LlmProvider llm(String reply) {
        LlmProvider provider = mock(LlmProvider.class);
        when(provider.available()).thenReturn(true);
        when(provider.complete(anyString(), anyString(), anyInt())).thenReturn(Optional.of(reply));
        return provider;
    }

    private AiChatPlanner planner(LlmProvider provider, AiSearchProperties properties) {
        RuleBasedCriteriaExtractor extractor = new RuleBasedCriteriaExtractor(mock(GeocodingService.class));
        return new AiChatPlanner(provider, properties, JsonMapper.builder().build(), extractor);
    }

    private AiSearchProperties properties(boolean llmEnabled) {
        return new AiSearchProperties(
                "local-hash", 256, "local-hash-v1", "", "", 8000,
                llmEnabled, true, false, "https://llm.invalid", "test-key", "test-model", 12000,
                false, "https://photon.komoot.io/api", 6000, 30, 2, 500,
                300, 6, 24, 50.0, 300_000L, 60_000L);
    }
}
