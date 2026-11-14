package rentalhub_be.ai.rag;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import rentalhub_be.ai.model.SearchCriteria;
import rentalhub_be.common.constant.HostelStatus;
import rentalhub_be.common.constant.PostStatus;
import rentalhub_be.common.constant.RoomStatus;
import rentalhub_be.entities.Hostel;
import rentalhub_be.entities.Post;
import rentalhub_be.entities.Room;

class RerankerTest {

    private Post post(long price) {
        Hostel hostel = new Hostel();
        hostel.setId(30L);
        hostel.setName("Nhà trọ An");
        hostel.setAddress("12 Lê Lợi");
        hostel.setStatus(HostelStatus.ACTIVE);
        hostel.setLatitude(BigDecimal.valueOf(13.7663));
        hostel.setLongitude(BigDecimal.valueOf(109.2196));
        Room room = new Room();
        room.setId(20L);
        room.setHostel(hostel);
        room.setName("Phòng 101");
        room.setDescription("Phòng thoáng");
        room.setPrice(BigDecimal.valueOf(price));
        room.setArea(BigDecimal.valueOf(25));
        room.setStatus(RoomStatus.AVAILABLE);
        Post post = new Post();
        post.setId(10L);
        post.setRoom(room);
        post.setTitle("Cho thuê phòng 101");
        post.setDescription("Phòng đẹp");
        post.setStatus(PostStatus.PUBLISHED);
        post.setCreatedAt(LocalDateTime.now());
        return post;
    }

    private Reranker.RerankContext context(SearchCriteria criteria, boolean fusionAvailable) {
        return new Reranker.RerankContext(criteria, false, false, null,
                Map.of(), Map.of(), fusionAvailable, false);
    }

    @Test
    void rerank_inBudgetExplainsExactPriceMatch() {
        SearchCriteria criteria = new SearchCriteria();
        criteria.maxPrice(BigDecimal.valueOf(2_000_000));

        Reranker.RerankOutcome outcome = Reranker.rerank(
                context(criteria, false), post(1_500_000), 0.7, null, 0.0);

        assertTrue(outcome.reasons().contains("Đúng khoảng giá"));
        assertTrue(outcome.score() >= 0.0 && outcome.score() <= 1.0);
    }

    @Test
    void rerank_overBudgetExplainsOverageWithoutHidingIt() {
        SearchCriteria criteria = new SearchCriteria();
        criteria.maxPrice(BigDecimal.valueOf(1_000_000));

        Reranker.RerankOutcome outcome = Reranker.rerank(
                context(criteria, false), post(1_500_000), 0.9, null, 0.0);

        assertTrue(outcome.reasons().stream().anyMatch(reason -> reason.contains("Vượt ngân sách")),
                String.valueOf(outcome.reasons()));
    }

    @Test
    void rerank_fusionScoreIncreasesFinalScoreWhenVectorChannelActive() {
        SearchCriteria criteria = new SearchCriteria();
        Post post = post(1_500_000);

        double withoutFusion = Reranker.rerank(context(criteria, false), post, 0.6, null, 0.0).score();
        double withLowFusion = Reranker.rerank(context(criteria, true), post, 0.6, null, 0.0).score();
        double withHighFusion = Reranker.rerank(context(criteria, true), post, 0.6, null, 1.0).score();

        assertTrue(withHighFusion > withLowFusion, "fusion cao phải làm điểm cao hơn");
        assertTrue(withLowFusion <= withoutFusion + 1e-9,
                "fusion thấp không được tăng điểm so với khi tắt fusion");
    }

    @Test
    void rerank_omitsSemanticWeightWhenNoVectorWasRetrieved() {
        SearchCriteria criteria = new SearchCriteria();
        Post post = post(1_500_000);

        Reranker.RerankOutcome unavailable = Reranker.rerank(
                context(criteria, false), post, 0.0, null, 0.0, false);
        Reranker.RerankOutcome available = Reranker.rerank(
                context(criteria, false), post, 0.5, null, 0.0, true);

        assertEquals(0.0, unavailable.semanticScore(), 1e-9);
        assertTrue(unavailable.score() > available.score());
    }

    @Test
    void rerank_distanceAddsReasonAndContributesToScore() {
        SearchCriteria criteria = new SearchCriteria();
        criteria.radiusKm(5.0);
        Reranker.RerankContext context = new Reranker.RerankContext(
                criteria, true, true, "Đại học Quy Nhơn", Map.of(), Map.of(), false, false);

        Reranker.RerankOutcome outcome = Reranker.rerank(context, post(1_500_000), 0.6, 1.2, 0.0);

        assertTrue(outcome.reasons().stream().anyMatch(reason -> reason.contains("Trong bán kính")));
    }

    @Test
    void rerank_amenitiesMatchIsExplained() {
        SearchCriteria criteria = new SearchCriteria();
        criteria.addAmenity("AIR_CONDITIONER");
        Map<Long, List<String>> amenityNames = Map.of(20L, List.of("Máy lạnh"));
        Reranker.RerankContext context = new Reranker.RerankContext(
                criteria, false, false, null, amenityNames,
                Map.of("AIR_CONDITIONER", "Máy lạnh"), false, true);

        Reranker.RerankOutcome outcome = Reranker.rerank(context, post(1_500_000), 0.6, null, 0.0);
        assertEquals(1.0, outcome.amenityScore(), 1e-9);
        assertTrue(outcome.reasons().contains("Đủ tiện ích: Máy lạnh"));
    }
}
