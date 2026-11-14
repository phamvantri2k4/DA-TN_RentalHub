package rentalhub_be.ai.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import rentalhub_be.ai.model.SearchCriteria;

/** Chốt chặn chống bịa: LLM chỉ được dùng số liệu/địa điểm có bằng chứng. */
class CriteriaGuardTest {

    private static final Set<String> AMENITIES = Set.of("WIFI", "AIR_CONDITIONER", "PARKING");

    private ChatPlan plan(ChatIntent intent, String location, String keyword, BigDecimal minPrice,
            BigDecimal maxPrice, BigDecimal minArea, BigDecimal maxArea, List<String> amenities,
            Double radiusKm) {
        return new ChatPlan(intent, true, null, location, keyword, minPrice, maxPrice, minArea,
                maxArea, amenities, radiusKm, null, null);
    }

    @Test
    void dropsInventedPriceWhenMessageHasNoNumber() {
        ChatPlan raw = plan(ChatIntent.SEARCH_ROOM, null, null, null,
                BigDecimal.valueOf(2_000_000), null, null, List.of(), null);

        ChatPlan result = CriteriaGuard.sanitize("tìm trọ giá rẻ ở hồ chí minh", new SearchCriteria(),
                raw, AMENITIES);

        assertNull(result.minPrice());
        assertNull(result.maxPrice());
    }

    @Test
    void keepsPriceWhenMessageHasExplicitNumber() {
        ChatPlan raw = plan(ChatIntent.SEARCH_ROOM, null, null, null,
                BigDecimal.valueOf(2_000_000), null, null, List.of(), null);

        ChatPlan result = CriteriaGuard.sanitize("tìm trọ dưới 2 triệu", new SearchCriteria(), raw,
                AMENITIES);

        assertEquals(0, result.maxPrice().compareTo(BigDecimal.valueOf(2_000_000)));
    }

    @Test
    void keepsInheritedPriceForModifyIntent() {
        SearchCriteria prior = new SearchCriteria();
        prior.maxPrice(BigDecimal.valueOf(3_000_000));
        ChatPlan raw = plan(ChatIntent.MODIFY_SEARCH, null, null, null,
                BigDecimal.valueOf(3_000_000), null, null, List.of(), null);

        ChatPlan result = CriteriaGuard.sanitize("thêm máy lạnh nhé", prior, raw, AMENITIES);

        assertEquals(0, result.maxPrice().compareTo(BigDecimal.valueOf(3_000_000)));
    }

    @Test
    void dropsInventedLocationNotPresentInMessage() {
        ChatPlan raw = plan(ChatIntent.SEARCH_ROOM, "Đà Nẵng", null, null, null, null, null,
                List.of(), null);

        ChatPlan result = CriteriaGuard.sanitize("tìm trọ ở hồ chí minh", new SearchCriteria(), raw,
                AMENITIES);

        assertNull(result.location());
    }

    @Test
    void acceptsLocationWithDiacriticsWhenMessageIsUnaccented() {
        ChatPlan raw = plan(ChatIntent.SEARCH_ROOM, "Hồ Chí Minh", null, null, null, null, null,
                List.of(), null);

        ChatPlan result = CriteriaGuard.sanitize("tim tro o ho chi minh", new SearchCriteria(), raw,
                AMENITIES);

        assertEquals("Hồ Chí Minh", result.location());
    }

    @Test
    void acceptsCommonAbbreviation() {
        ChatPlan raw = plan(ChatIntent.SEARCH_ROOM, "Hồ Chí Minh", null, null, null, null, null,
                List.of(), null);

        ChatPlan result = CriteriaGuard.sanitize("tìm trọ ở hcm", new SearchCriteria(), raw,
                AMENITIES);

        assertEquals("Hồ Chí Minh", result.location());
    }

    @Test
    void acceptsFullAdministrativeNameWhenMessageUsesAbbreviation() {
        ChatPlan raw = plan(ChatIntent.SEARCH_ROOM, "Thành phố Hồ Chí Minh", null, null, null, null,
                null, List.of(), null);

        ChatPlan result = CriteriaGuard.sanitize("tìm trọ ở hcm", new SearchCriteria(), raw, AMENITIES);

        assertEquals("Thành phố Hồ Chí Minh", result.location());
    }

    @Test
    void acceptsAbbreviatedLocationWhenMessageUsesFullName() {
        ChatPlan raw = plan(ChatIntent.SEARCH_ROOM, "TP. HCM", null, null, null, null, null,
                List.of(), null);

        ChatPlan result = CriteriaGuard.sanitize("tìm trọ ở thành phố hồ chí minh", new SearchCriteria(),
                raw, AMENITIES);

        assertEquals("TP. HCM", result.location());
    }

    @Test
    void acceptsSaiGonAliasForHoChiMinh() {
        ChatPlan raw = plan(ChatIntent.SEARCH_ROOM, "Hồ Chí Minh", null, null, null, null, null,
                List.of(), null);

        ChatPlan result = CriteriaGuard.sanitize("tìm trọ ở sài gòn", new SearchCriteria(), raw,
                AMENITIES);

        assertEquals("Hồ Chí Minh", result.location());
    }

    @Test
    void acceptsInheritedLocationOnModifyEvenWithAdministrativePrefix() {
        SearchCriteria prior = new SearchCriteria();
        prior.locationText("Quận 1");
        prior.locationRequested(true);
        ChatPlan raw = plan(ChatIntent.MODIFY_SEARCH, "Quận 1", null, null, null, null, null,
                List.of(), null);

        ChatPlan result = CriteriaGuard.sanitize("thêm máy lạnh nhé", prior, raw, AMENITIES);

        assertEquals("Quận 1", result.location());
    }

    @Test
    void dropsGenericAdministrativeWordAsLocation() {
        ChatPlan raw = plan(ChatIntent.SEARCH_ROOM, "thành phố", null, null, null, null, null,
                List.of(), null);

        ChatPlan result = CriteriaGuard.sanitize("tìm trọ ở thành phố", new SearchCriteria(), raw,
                AMENITIES);

        assertNull(result.location());
    }

    @Test
    void dropsInventedAreaAndRadius() {
        ChatPlan raw = plan(ChatIntent.SEARCH_ROOM, null, null, null, null,
                BigDecimal.valueOf(20), BigDecimal.valueOf(30), List.of(), 5.0);

        ChatPlan result = CriteriaGuard.sanitize("tìm trọ ở quy nhơn", new SearchCriteria(), raw,
                AMENITIES);

        assertNull(result.minArea());
        assertNull(result.maxArea());
        assertNull(result.radiusKm());
    }

    @Test
    void keepsExplicitAreaAndRadius() {
        ChatPlan raw = plan(ChatIntent.SEARCH_ROOM, null, null, null, null,
                BigDecimal.valueOf(20), null, List.of(), 3.0);

        ChatPlan result = CriteriaGuard.sanitize("tìm trọ 20m2 trong bán kính 3km", new SearchCriteria(),
                raw, AMENITIES);

        assertEquals(0, result.minArea().compareTo(BigDecimal.valueOf(20)));
        assertEquals(3.0, result.radiusKm());
    }

    @Test
    void filtersAmenitiesToRealCatalog() {
        ChatPlan raw = plan(ChatIntent.SEARCH_ROOM, null, null, null, null, null, null,
                List.of("WIFI", "INVENTED"), null);

        ChatPlan result = CriteriaGuard.sanitize("có wifi", new SearchCriteria(), raw, AMENITIES);

        assertEquals(List.of("WIFI"), result.amenities());
    }

    @Test
    void stripsLocationTokensFromKeyword() {
        ChatPlan raw = plan(ChatIntent.SEARCH_ROOM, "Hồ Chí Minh", "trọ hồ chí minh giá rẻ",
                null, null, null, null, List.of(), null);

        ChatPlan result = CriteriaGuard.sanitize("tìm trọ giá rẻ ở hồ chí minh", new SearchCriteria(),
                raw, AMENITIES);

        assertNull(result.keyword());
    }

    @Test
    void dropsKeywordThatIsOnlySoftPriceWords() {
        ChatPlan raw = plan(ChatIntent.SEARCH_ROOM, null, "giá rẻ", null, null, null, null,
                List.of(), null);

        ChatPlan result = CriteriaGuard.sanitize("tìm trọ giá rẻ", new SearchCriteria(), raw,
                AMENITIES);

        assertNull(result.keyword());
    }

    @Test
    void dropsPriceThatDoesNotMatchNumberInMessage() {
        ChatPlan raw = plan(ChatIntent.SEARCH_ROOM, null, null, null,
                BigDecimal.valueOf(5_000_000), null, null, List.of(), null);

        ChatPlan result = CriteriaGuard.sanitize("tìm trọ dưới 2 triệu", new SearchCriteria(), raw,
                AMENITIES);

        assertNull(result.maxPrice());
    }

    @Test
    void doesNotTurnBudgetCeilingIntoMinimum() {
        ChatPlan raw = plan(ChatIntent.SEARCH_ROOM, null, null,
                BigDecimal.valueOf(2_000_000), BigDecimal.valueOf(2_000_000), null, null,
                List.of(), null);

        ChatPlan result = CriteriaGuard.sanitize("tìm trọ 2 triệu", new SearchCriteria(), raw,
                AMENITIES);

        assertNull(result.minPrice());
        assertEquals(0, result.maxPrice().compareTo(BigDecimal.valueOf(2_000_000)));
    }

    @Test
    void keepsRangePriceWithBothEndpoints() {
        ChatPlan raw = plan(ChatIntent.SEARCH_ROOM, null, null,
                BigDecimal.valueOf(2_000_000), BigDecimal.valueOf(3_000_000), null, null,
                List.of(), null);

        ChatPlan result = CriteriaGuard.sanitize("tìm trọ từ 2 đến 3 triệu", new SearchCriteria(),
                raw, AMENITIES);

        assertEquals(0, result.minPrice().compareTo(BigDecimal.valueOf(2_000_000)));
        assertEquals(0, result.maxPrice().compareTo(BigDecimal.valueOf(3_000_000)));
    }

    @Test
    void dropsAreaThatDoesNotMatchNumberInMessage() {
        ChatPlan raw = plan(ChatIntent.SEARCH_ROOM, null, null, null, null,
                BigDecimal.valueOf(30), null, List.of(), null);

        ChatPlan result = CriteriaGuard.sanitize("tìm trọ 20m2", new SearchCriteria(), raw, AMENITIES);

        assertNull(result.minArea());
    }

    @Test
    void searchIntentWithoutLocationStillCountsAsInScope() {
        ChatPlan raw = plan(ChatIntent.SEARCH_ROOM, null, "phòng trọ", null, null, null, null,
                List.of(), null);

        ChatPlan result = CriteriaGuard.sanitize("tìm phòng trọ", new SearchCriteria(), raw, AMENITIES);

        assertTrue(result.shouldSearch());
    }
}
