package rentalhub_be.dto.reviews;

import java.time.LocalDateTime;
import java.util.List;

public record RoomReviewSummaryResponse(
        Long roomId,
        long totalReviews,
        Double averageRating,
        RatingDistribution ratingDistribution,
        SentimentDistribution sentimentDistribution,
        List<AspectStatistic> aspectStatistics,
        List<VisibleReview> reviews,
        String summary,
        List<String> positiveAspects,
        List<String> negativeAspects,
        String status,
        LocalDateTime lastSummarizedAt) {

    public record RatingDistribution(long oneStar, long twoStars, long threeStars, long fourStars, long fiveStars) {
    }

    public record SentimentDistribution(long positive, long neutral, long negative, long mixed) {
    }

    public record AspectStatistic(String aspect, long mentions, long positive, long neutral, long negative) {
    }

    public record VisibleReview(Long id, Integer rating, String comment, java.time.LocalDateTime createdAt) { }
}
