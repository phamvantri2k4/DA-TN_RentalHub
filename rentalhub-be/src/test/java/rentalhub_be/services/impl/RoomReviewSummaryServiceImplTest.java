package rentalhub_be.services.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import rentalhub_be.ai.llm.LlmProvider;
import rentalhub_be.ai.review.ReviewAspectAnalyzer;
import rentalhub_be.entities.Review;
import rentalhub_be.entities.RoomReviewSummaryState;
import rentalhub_be.repository.ReviewRepository;
import rentalhub_be.repository.ReviewRepository.RoomReviewStatistics;
import rentalhub_be.repository.RoomReviewSummaryStateRepository;
import rentalhub_be.services.RoomService;
import tools.jackson.databind.json.JsonMapper;

class RoomReviewSummaryServiceImplTest {

    private ReviewRepository reviews;
    private RoomReviewSummaryStateRepository states;
    private RoomService rooms;
    private LlmProvider llm;
    private RoomReviewSummaryServiceImpl service;

    @BeforeEach
    void setUp() {
        reviews = mock(ReviewRepository.class);
        states = mock(RoomReviewSummaryStateRepository.class);
        rooms = mock(RoomService.class);
        llm = mock(LlmProvider.class);
        when(rooms.existsById(10L)).thenReturn(true);
        when(llm.available()).thenReturn(false);
        when(states.findById(10L)).thenReturn(Optional.empty());
        when(states.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        service = new RoomReviewSummaryServiceImpl(reviews, states, rooms,
                new ReviewAspectAnalyzer(), llm, JsonMapper.builder().build());
    }

    @Test
    void emptyRoomDoesNotCallLlmAndReturnsNullRating() {
        RoomReviewStatistics roomStats = stats(0, null);
        when(reviews.summarizeVisibleByRoomId(10L)).thenReturn(roomStats);
        var result = service.getSummary(10L);
        assertEquals(0, result.totalReviews());
        assertNull(result.averageRating());
        assertEquals("Chưa có đánh giá.", result.summary());
        verify(reviews, never()).findVisibleByRoomId(10L);
        verify(llm, never()).complete(any(), any(), anyInt());
    }

    @Test
    void refreshRebuildsSummaryFromCurrentVisibleReviews() {
        RoomReviewStatistics roomStats = stats(2, 4.5);
        when(reviews.summarizeVisibleByRoomId(10L)).thenReturn(roomStats);
        when(reviews.findVisibleByRoomId(10L)).thenReturn(List.of(
                review(1L, 5, "Phòng rộng, sạch sẽ."),
                review(2L, 4, "Phòng rộng và thoáng.")));

        var result = service.refreshSummary(10L);

        assertEquals("READY", result.status());
        assertEquals(2, result.totalReviews());
        assertTrue(result.summary().contains("không gian"));
        verify(reviews).findVisibleByRoomId(10L);
    }

    @Test
    void returnsDbRatingAndOnlyReportsRepeatedAspectEvidence() {
        RoomReviewStatistics roomStats = stats(2, 4.5);
        when(reviews.summarizeVisibleByRoomId(10L)).thenReturn(roomStats);
        when(reviews.findVisibleByRoomId(10L)).thenReturn(List.of(
                review(1L, 5, "Phòng rộng, sạch sẽ."),
                review(2L, 4, "Phòng rộng nhưng giá cao.")));

        var result = service.getSummary(10L);

        assertEquals(4.5, result.averageRating());
        assertEquals(2, result.totalReviews());
        assertEquals(2, result.reviews().size());
        assertTrue(result.positiveAspects().stream().anyMatch(item -> item.contains("không gian")));
        assertTrue(result.negativeAspects().isEmpty(), "one mention cannot be promoted as a common negative");
        assertTrue(result.summary().contains("không gian"));
    }

    @Test
    void failedLlmFallsBackToCurrentEvidenceSummaryInsteadOfServingOldCache() {
        RoomReviewSummaryState old = new RoomReviewSummaryState();
        old.setRoomId(10L);
        old.setSummary("summary cũ");
        old.setStatus("DIRTY");
        old.setSourceReviewCount(1L);
        old.setPositiveAspectsJson("[]");
        old.setNegativeAspectsJson("[]");
        when(states.findById(10L)).thenReturn(Optional.of(old));
        RoomReviewStatistics roomStats = stats(1, 4.0);
        when(reviews.summarizeVisibleByRoomId(10L)).thenReturn(roomStats);
        when(reviews.findVisibleByRoomId(10L)).thenReturn(List.of(review(1L, 4,
                "Phòng rộng, sạch sẽ.")));
        when(llm.available()).thenReturn(true);
        when(llm.complete(any(), any(), anyInt())).thenThrow(new IllegalStateException("provider failure"));

        var result = service.getSummary(10L);

        assertEquals("READY", result.status());
        assertTrue(result.summary().startsWith("Có 1 đánh giá hiển thị"));
        assertTrue(!"summary cũ".equals(old.getSummary()));
    }

    private RoomReviewStatistics stats(long total, Double average) {
        RoomReviewStatistics stats = mock(RoomReviewStatistics.class);
        when(stats.getTotalReviews()).thenReturn(total);
        when(stats.getAverageRating()).thenReturn(average);
        when(stats.getOneStars()).thenReturn(0L);
        when(stats.getTwoStars()).thenReturn(0L);
        when(stats.getThreeStars()).thenReturn(0L);
        when(stats.getFourStars()).thenReturn(total);
        when(stats.getFiveStars()).thenReturn(0L);
        return stats;
    }

    private Review review(Long id, int rating, String comment) {
        Review review = new Review();
        review.setId(id);
        review.setRoomId(10L);
        review.setRating(rating);
        review.setComment(comment);
        review.setStatus("VISIBLE");
        review.setCreatedAt(LocalDateTime.now());
        return review;
    }
}
