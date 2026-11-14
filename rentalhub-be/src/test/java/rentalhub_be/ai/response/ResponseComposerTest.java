package rentalhub_be.ai.response;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.mockito.ArgumentCaptor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import rentalhub_be.ai.config.AiSearchProperties;
import rentalhub_be.ai.llm.LlmProvider;
import rentalhub_be.ai.model.SearchCriteria;
import rentalhub_be.ai.support.AiTestProperties;

class ResponseComposerTest {

    private LlmProvider llmProvider;
    private ResponseComposer composer;

    @BeforeEach
    void setUp() {
        llmProvider = mock(LlmProvider.class);
        when(llmProvider.available()).thenReturn(false);
        AiSearchProperties properties = AiTestProperties.defaults();
        composer = new ResponseComposer(llmProvider, properties);
    }

    private ResponseComposer.NarrativeContext context(
            SearchCriteria criteria, int shown, long total, boolean nearMatch, List<String> unmet,
            boolean locationRequested, boolean locationResolved, String locationDisplay, Double radiusKm,
            List<String> titles) {
        return new ResponseComposer.NarrativeContext(
                criteria, Map.of("AIR_CONDITIONER", "Máy lạnh"), shown, total, nearMatch, unmet,
                List.of(), List.of(), locationRequested, locationResolved, locationDisplay,
                radiusKm, titles);
    }

    @Test
    void emptyResult_saysNothingFoundAndSuggestsBroadening() {
        SearchCriteria criteria = new SearchCriteria();
        criteria.maxPrice(BigDecimal.valueOf(1_000_000));
        String answer = composer.compose(context(criteria, 0, 0, false, List.of(), false, false, null, null, List.of()));
        assertTrue(answer.contains("chưa có phòng nào đáp ứng đủ yêu cầu"), answer);
        assertTrue(answer.contains("giá tối đa 1.000.000đ"), answer);
        assertTrue(answer.contains("tăng ngân sách"), answer);
        assertTrue(answer.contains("thay vì tự bỏ bớt"), answer);
    }

    @Test
    void withResults_mentionsRealCountAndSampleTitles() {
        SearchCriteria criteria = new SearchCriteria();
        String answer = composer.compose(context(criteria, 2, 5, false, List.of(), false, false, null, null,
                List.of("Phòng 101", "Phòng 202")));
        assertTrue(answer.contains("5 phòng đang trống phù hợp"), answer);
        assertTrue(answer.contains("Phòng 101") && answer.contains("Phòng 202"), answer);
        assertTrue(answer.contains("Đang hiển thị 2 phòng"), answer);
    }

    @Test
    void deterministicReply_doesNotUseRoboticMemoryPrefix() {
        String answer = composer.compose(
                context(new SearchCriteria(), 1, 1, false, List.of(), false, false, null, null, List.of()),
                rentalhub_be.ai.rag.RagContext.empty(),
                List.of(new ResponseComposer.ConversationTurn("USER", "tìm phòng gần trường")));

        assertTrue(!answer.startsWith("Mình đã ghi nhớ các tiêu chí bạn vừa trao đổi."), answer);
        assertTrue(answer.contains("1 phòng đang trống phù hợp"), answer);
    }

    @Test
    void llmReceivesRecentConversationForFollowUpUnderstanding() {
        when(llmProvider.available()).thenReturn(true);
        when(llmProvider.complete(anyString(), anyString(), eq(700)))
                .thenReturn(java.util.Optional.of("Mình tìm thấy một lựa chọn phù hợp."));
        AiSearchProperties properties = new AiSearchProperties(
                "local-hash", 256, "local-hash-v1", "", "", 8000,
                true, false, true, "http://localhost", "test-key", "test-model", 12000,
                false, "https://photon.komoot.io/api", 6000, 30, 2, 500,
                300, 6, 24, 50.0, 300_000L, 60_000L);
        ResponseComposer llmComposer = new ResponseComposer(llmProvider, properties);
        var rag = new rentalhub_be.ai.rag.RagContext(
                "rẻ hơn", "Post ID: 10\nTên phòng: Phòng 101\nGiá: 1.500.000đ",
                List.of(10L), 1, true);

        llmComposer.compose(
                context(new SearchCriteria(), 1, 1, false, List.of(), false, false, null, null, List.of("Phòng 101")),
                rag,
                List.of(new ResponseComposer.ConversationTurn("USER", "Tìm phòng gần Đại học Quy Nhơn"),
                        new ResponseComposer.ConversationTurn("ASSISTANT", "Mình đã tìm thấy phòng.")));

        ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);
        verify(llmProvider).complete(anyString(), prompt.capture(), eq(700));
        assertTrue(prompt.getValue().contains("LỊCH SỬ GẦN ĐÂY"), prompt.getValue());
        assertTrue(prompt.getValue().contains("Tìm phòng gần Đại học Quy Nhơn"), prompt.getValue());
        assertTrue(prompt.getValue().contains("CÂU HỎI NGƯỜI DÙNG: rẻ hơn"), prompt.getValue());
    }

    @Test
    void llmCanReplyNaturallyWhenNoRoomsMatchWithoutInventingAResult() {
        when(llmProvider.available()).thenReturn(true);
        when(llmProvider.complete(anyString(), anyString(), eq(700)))
                .thenReturn(java.util.Optional.of(
                        "Mình chưa tìm thấy phòng phù hợp với tiêu chí hiện tại. Bạn có thể nới ngân sách hoặc khu vực."));
        AiSearchProperties properties = new AiSearchProperties(
                "local-hash", 256, "local-hash-v1", "", "", 8000,
                true, false, true, "http://localhost", "test-key", "test-model", 12000,
                false, "https://photon.komoot.io/api", 6000, 30, 2, 500,
                300, 6, 24, 50.0, 300_000L, 60_000L);
        ResponseComposer llmComposer = new ResponseComposer(llmProvider, properties);

        String answer = llmComposer.compose(
                context(new SearchCriteria(), 0, 0, false, List.of(), false, false, null, null, List.of()),
                new rentalhub_be.ai.rag.RagContext("giá 2 triệu thì sao", "", List.of(), 0, false),
                List.of(new ResponseComposer.ConversationTurn("USER", "Tìm phòng dưới 3 triệu")));

        assertEquals("Mình chưa tìm thấy phòng phù hợp với tiêu chí hiện tại. Bạn có thể nới ngân sách hoặc khu vực.", answer);
    }

    @Test
    void llmCannotInventARoomWhenNoDocumentsWereRetrieved() {
        when(llmProvider.available()).thenReturn(true);
        when(llmProvider.complete(anyString(), anyString(), eq(700)))
                .thenReturn(java.util.Optional.of("Mình tìm thấy một phòng ở Hà Nội giá 1 triệu."));
        AiSearchProperties properties = new AiSearchProperties(
                "local-hash", 256, "local-hash-v1", "", "", 8000,
                true, false, true, "http://localhost", "test-key", "test-model", 12000,
                false, "https://photon.komoot.io/api", 6000, 30, 2, 500,
                300, 6, 24, 50.0, 300_000L, 60_000L);
        ResponseComposer llmComposer = new ResponseComposer(llmProvider, properties);

        String answer = llmComposer.compose(
                context(new SearchCriteria(), 0, 0, false, List.of(), false, false, null, null, List.of()),
                new rentalhub_be.ai.rag.RagContext("phòng trọ", "", List.of(), 0, false), List.of());

        assertTrue(answer.contains("chưa có phòng nào đáp ứng đủ yêu cầu"), answer);
        assertTrue(!answer.contains("Hà Nội"), answer);
        assertTrue(!answer.contains("1 triệu"), answer);
    }

    @Test
    void nearMatchFlag_neverLabelsViolatingRoomsAsMatching() {
        SearchCriteria criteria = new SearchCriteria();
        String answer = composer.compose(context(criteria, 1, 1, true, List.of("tiện ích (AIR_CONDITIONER)"),
                false, false, null, null, List.of("Phòng 101")));
        assertTrue(!answer.contains("nới bớt"), answer);
        assertTrue(answer.contains("1 phòng đang trống phù hợp"), answer);
    }

    @Test
    void unverifiedAmenities_disclosesThatNoRoomDataExists() {
        SearchCriteria criteria = new SearchCriteria();
        criteria.addAmenity("AIR_CONDITIONER");
        ResponseComposer.NarrativeContext ctx = new ResponseComposer.NarrativeContext(
                criteria, Map.of("AIR_CONDITIONER", "Máy lạnh"), 3, 3, false, List.of(),
                List.of(), List.of("AIR_CONDITIONER"), false, false, null, null,
                List.of("Phòng 101"));
        String answer = composer.compose(ctx);
        assertTrue(answer.contains("Chưa có dữ liệu tiện ích phòng nào"), answer);
        assertTrue(answer.contains("Máy lạnh"), answer);
        assertTrue(answer.contains("KHÔNG được lọc"), answer);
    }

    @Test
    void radiusWithoutLocation_isNotClaimedAsApplied() {
        SearchCriteria criteria = new SearchCriteria();
        criteria.radiusKm(5.0);
        String answer = composer.compose(context(criteria, 1, 1, false, List.of(),
                false, false, null, 5.0, List.of("Phòng 101")));
        // Chi tiết "chưa có địa điểm mốc" do locationNote của response đảm nhiệm; câu trả lời
        // không được khẳng định đã lọc theo bán kính khi chưa có mốc.
        assertTrue(!answer.toLowerCase().contains("bán kính"), answer);
    }

    @Test
    void noLocation_doesNotMentionDistance() {
        SearchCriteria criteria = new SearchCriteria();
        String answer = composer.compose(context(criteria, 0, 0, false, List.of(), false, false, null, null, List.of()));
        assertTrue(!answer.contains("km"), answer);
        assertTrue(!answer.contains("đường chim bay"), answer);
    }
}
