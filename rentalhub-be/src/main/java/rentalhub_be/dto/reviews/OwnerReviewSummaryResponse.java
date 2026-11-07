package rentalhub_be.dto.reviews;

public record OwnerReviewSummaryResponse(
        Long ownerId,
        long totalReviews,
        double averageRating,
        long fiveStars,
        long fourStars,
        long threeStars,
        long twoStars,
        long oneStars,
        Double ownerAverageRating,
        long ownerTotalRated) {
}
