package rentalhub_be.ai.review;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import rentalhub_be.ai.review.ReviewAspectAnalyzer.Sentiment;

class ReviewAspectAnalyzerTest {

    private final ReviewAspectAnalyzer analyzer = new ReviewAspectAnalyzer();

    @Test
    void keepsBothAspectsAndMixedSentimentFromVietnameseComment() {
        var result = analyzer.analyze("  Phòng khá rộng, sạch sẽ, chủ trọ thân thiện nhưng tiền điện hơi cao.  ");
        assertEquals(Sentiment.MIXED, result.sentiment());
        assertTrue(result.aspects().stream().anyMatch(a -> a.aspect().equals("Space")));
        assertTrue(result.aspects().stream().anyMatch(a -> a.aspect().equals("Cleanliness")));
        assertTrue(result.aspects().stream().anyMatch(a -> a.aspect().equals("Landlord")));
        assertTrue(result.aspects().stream().anyMatch(a -> a.aspect().equals("Utilities")
                && a.sentiment() == Sentiment.NEGATIVE), result.toString());
    }

    @Test
    void sentimentIsBasedOnCommentNotRating() {
        var mixed = analyzer.analyze("Phòng đẹp nhưng giá hơi cao.");
        assertEquals(Sentiment.MIXED, mixed.sentiment(), mixed.toString());
        assertEquals(Sentiment.NEUTRAL, analyzer.analyze("Phòng bình thường, không có gì nổi bật.").sentiment());
    }

    @Test
    void removesControlNoiseAndDetectsEmptyOrTooShortContent() {
        assertEquals("Phòng sạch sẽ", analyzer.clean("  Phòng\n sạch\u0000 sẽ  "));
        assertEquals(Sentiment.NEUTRAL, analyzer.analyze("ok").sentiment());
        assertFalse(analyzer.analyze("Phòng sạch nhưng cách âm kém.").aspects().isEmpty());
    }
}
