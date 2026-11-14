package rentalhub_be.ai.nlu;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import rentalhub_be.ai.geocoding.GeocodingService;
import rentalhub_be.ai.model.SearchCriteria;

class RuleBasedCriteriaExtractorTest {

    private GeocodingService geocodingService;
    private RuleBasedCriteriaExtractor extractor;

    @BeforeEach
    void setUp() {
        geocodingService = mock(GeocodingService.class);
        when(geocodingService.detectKnownPlace(anyString())).thenReturn(Optional.empty());
        extractor = new RuleBasedCriteriaExtractor(geocodingService);
    }

    private SearchCriteria extract(String query) {
        return extractor.extract(query, new SearchCriteria());
    }

    @Test
    void extractsPriceRangeWhenUnitOnlyOnSecondNumber() {
        SearchCriteria criteria = extract("phòng trọ 2-3 triệu");
        assertEquals(0, criteria.minPrice().compareTo(BigDecimal.valueOf(2_000_000)));
        assertEquals(0, criteria.maxPrice().compareTo(BigDecimal.valueOf(3_000_000)));
    }

    @Test
    void extractsPriceRangeWithDecimalMin() {
        SearchCriteria criteria = extract("phòng 1.5-2 triệu");
        assertEquals(0, criteria.minPrice().compareTo(BigDecimal.valueOf(1_500_000)));
        assertEquals(0, criteria.maxPrice().compareTo(BigDecimal.valueOf(2_000_000)));
    }

    @Test
    void extractsMaxPriceFromDuoiKeyword() {
        SearchCriteria criteria = extract("phòng dưới 3 triệu");
        assertNull(criteria.minPrice());
        assertEquals(0, criteria.maxPrice().compareTo(BigDecimal.valueOf(3_000_000)));
    }

    @Test
    void extractsMinPriceFromTrenKeyword() {
        SearchCriteria criteria = extract("phòng trên 2 triệu");
        assertEquals(0, criteria.minPrice().compareTo(BigDecimal.valueOf(2_000_000)));
        assertNull(criteria.maxPrice());
    }

    @Test
    void extractsBareBudgetAsMaxPrice() {
        SearchCriteria criteria = extract("phòng 2 triệu");
        assertEquals(0, criteria.maxPrice().compareTo(BigDecimal.valueOf(2_000_000)));
    }

    @Test
    void treatsCheapStudentAndPremiumAsSoftPreferencesNotInventedPriceLimits() {
        SearchCriteria cheap = extract("tìm trọ giá rẻ ở thành phố Hồ Chí Minh");
        assertNull(cheap.minPrice());
        assertNull(cheap.maxPrice());
        assertEquals("PRICE_ASC", cheap.sort());

        SearchCriteria student = extract("phòng cho sinh viên gần trường");
        assertNull(student.maxPrice());
        assertEquals("PRICE_ASC", student.sort());

        SearchCriteria premium = extract("phòng cao cấp ở Quy Nhơn");
        assertNull(premium.minPrice());
        assertEquals("PRICE_DESC", premium.sort());
    }

    @Test
    void parsesCheapPreferenceBeforeLocationAndKeepsFullCityName() {
        SearchCriteria criteria = extract("tìm trọ ở hồ chí minh giá rẻ");

        assertNull(criteria.minPrice());
        assertNull(criteria.maxPrice());
        assertEquals("PRICE_ASC", criteria.sort());
        assertEquals("ho chi minh", criteria.locationText());
        assertNull(criteria.keyword());
    }

    @Test
    void stripsBareCheapComparativeAndKeepsExplicitPriceAsTheOnlyPriceFilter() {
        SearchCriteria criteria = extract("tìm trọ giá rẻ hơn 2 triệu ở hồ chí minh");

        assertNull(criteria.minPrice());
        assertEquals(0, criteria.maxPrice().compareTo(BigDecimal.valueOf(2_000_000)));
        assertEquals("ho chi minh", criteria.locationText());
        assertNull(criteria.keyword());
    }

    @Test
    void extractsAreaRange() {
        SearchCriteria criteria = extract("phòng 20-25m2");
        assertEquals(0, criteria.minArea().compareTo(BigDecimal.valueOf(20)));
        assertEquals(0, criteria.maxArea().compareTo(BigDecimal.valueOf(25)));
    }

    @Test
    void extractsSingleAreaWithUnderKeyword() {
        SearchCriteria criteria = extract("phòng dưới 20m2");
        assertNull(criteria.minArea());
        assertEquals(0, criteria.maxArea().compareTo(BigDecimal.valueOf(20)));
    }

    @Test
    void extractsRadiusInKm() {
        SearchCriteria criteria = extract("trong bán kính 3km quanh trung tâm");
        assertEquals(3.0, criteria.radiusKm());
    }

    @Test
    void extractsRadiusInMeters() {
        SearchCriteria criteria = extract("phòng trong vòng 500m");
        assertEquals(0.5, criteria.radiusKm());
    }

    @Test
    void extractsStreetLocationWhenRoadTypeIsIncluded() {
        SearchCriteria criteria = extract("tìm trọ ở đường Vũ Bảo");
        assertEquals("vu bao", criteria.locationText());
        assertTrue(criteria.locationRequested());
    }

    @Test
    void extractsUniversityLocationAndNearestIntent() {
        when(geocodingService.detectKnownPlace(anyString())).thenReturn(Optional.of("Đại học Quy Nhơn"));
        SearchCriteria criteria = extract("tìm trọ gần Đại học Quy Nhơn");
        assertEquals("Đại học Quy Nhơn", criteria.locationText());
        assertTrue(criteria.locationRequested());
    }

    @Test
    void mapsAmenitySynonymsToRealCodes() {
        SearchCriteria criteria = extract("phòng có máy lạnh và chỗ để xe");
        assertTrue(criteria.amenities().contains("AIR_CONDITIONER"));
        assertTrue(criteria.amenities().contains("PARKING"));
    }

    @Test
    void mapsMezzanineWithoutCollapsingToGac() {
        SearchCriteria criteria = extract("phòng có gác lửng");
        assertTrue(criteria.amenities().contains("MEZZANINE"));
    }

    @Test
    void usesKnownPlaceFromGeocodingCache() {
        when(geocodingService.detectKnownPlace(anyString())).thenReturn(Optional.of("Đại học Quy Nhơn"));
        SearchCriteria criteria = extract("phòng gần đại học");
        assertTrue(criteria.locationRequested());
        assertEquals("Đại học Quy Nhơn", criteria.locationText());
    }

    @Test
    void extractsLocationAfterPreposition() {
        SearchCriteria criteria = extract("phòng trọ gần chợ lớn");
        assertTrue(criteria.locationRequested());
        assertEquals("cho lon", criteria.locationText());
    }

    @Test
    void extractsSortKeyword() {
        SearchCriteria criteria = extract("phòng mới nhất");
        assertEquals("NEWEST", criteria.sort());
    }

    @Test
    void doesNotInventCriteriaWhenUserStatesNone() {
        SearchCriteria criteria = extract("tìm phòng trọ giá rẻ");
        assertNull(criteria.minPrice());
        assertNull(criteria.maxPrice());
        assertNull(criteria.minArea());
        assertNull(criteria.maxArea());
        assertTrue(criteria.amenities().isEmpty());
        assertTrue(!criteria.locationRequested());
    }

    @Test
    void handlesMissingAccentsAndCombinedCriteria() {
        SearchCriteria criteria = extract(
                "phong gan dai hoc quy nhon duoi 2 trieu co may lanh");
        assertEquals(0, criteria.maxPrice().compareTo(BigDecimal.valueOf(2_000_000)));
        assertTrue(criteria.amenities().contains("AIR_CONDITIONER"));
        assertTrue(criteria.locationRequested());
        assertEquals("dai hoc quy nhon", criteria.locationText());
    }

    @Test
    void mergesPriorCriteriaForFollowUpTurns() {
        SearchCriteria prior = new SearchCriteria();
        prior.maxPrice(BigDecimal.valueOf(2_000_000));
        SearchCriteria criteria = extractor.extract("thêm máy lạnh", prior);
        assertEquals(0, criteria.maxPrice().compareTo(BigDecimal.valueOf(2_000_000)));
        assertTrue(criteria.amenities().contains("AIR_CONDITIONER"));
    }

    @Test
    void followUpCanRemoveAnAmenityAndClearOldPriceLimit() {
        SearchCriteria prior = new SearchCriteria();
        prior.maxPrice(BigDecimal.valueOf(2_000_000));
        prior.addAmenity("AIR_CONDITIONER");

        SearchCriteria criteria = extractor.extract("bỏ máy lạnh, không cần giới hạn giá nữa", prior);

        assertNull(criteria.minPrice());
        assertNull(criteria.maxPrice());
        assertTrue(criteria.amenities().isEmpty());
    }

    @Test
    void followUpReplacesTheOppositePriceBound() {
        SearchCriteria prior = new SearchCriteria();
        prior.maxPrice(BigDecimal.valueOf(2_000_000));

        SearchCriteria criteria = extractor.extract("trên 3 triệu", prior);

        assertEquals(0, criteria.minPrice().compareTo(BigDecimal.valueOf(3_000_000)));
        assertNull(criteria.maxPrice());
    }

    @Test
    void followUpAsksForCheaperResultsBySortingWithoutInventingABudget() {
        SearchCriteria prior = new SearchCriteria();
        prior.maxPrice(BigDecimal.valueOf(2_000_000));

        SearchCriteria criteria = extractor.extract("rẻ hơn", prior);

        assertEquals("PRICE_ASC", criteria.sort());
        assertEquals(0, criteria.maxPrice().compareTo(BigDecimal.valueOf(2_000_000)));
    }

    @Test
    void conversationalPriceFollowUpDoesNotCreateKeywordOrKeepQuestionWordAsLocation() {
        SearchCriteria prior = new SearchCriteria();
        prior.keyword("sao");
        prior.locationText("nao");
        prior.locationRequested(true);
        prior.maxPrice(BigDecimal.valueOf(1_500_000));

        SearchCriteria criteria = extractor.extract("giá 2 triệu thì sao", prior);

        assertEquals(0, criteria.maxPrice().compareTo(BigDecimal.valueOf(2_000_000)));
        assertNull(criteria.keyword());
        assertNull(criteria.locationText());
        assertTrue(!criteria.locationRequested());
    }

    @Test
    void genericQuestionAboutAreaDoesNotBecomeALocationOrKeyword() {
        SearchCriteria criteria = extract("tìm phòng ở khu vực nào dưới 2 triệu");

        assertEquals(0, criteria.maxPrice().compareTo(BigDecimal.valueOf(2_000_000)));
        assertNull(criteria.keyword());
        assertNull(criteria.locationText());
        assertTrue(!criteria.locationRequested());
    }

    @Test
    void fillerVerbAndGenericCityWordDoNotBecomeKeywordOrLocation() {
        SearchCriteria criteria = extract("kiếm phòng ở thành phố dưới 2 triệu");

        assertEquals(0, criteria.maxPrice().compareTo(BigDecimal.valueOf(2_000_000)));
        assertNull(criteria.keyword());
        assertNull(criteria.locationText());
        assertTrue(!criteria.locationRequested());
    }

    @Test
    void shortFollowUpBudgetKeepsPriorLocationAndAmenities() {
        SearchCriteria prior = new SearchCriteria();
        prior.locationText("dai hoc quy nhon");
        prior.locationRequested(true);
        prior.addAmenity("AIR_CONDITIONER");
        prior.maxPrice(BigDecimal.valueOf(2_500_000));

        SearchCriteria criteria = extractor.extract("dưới 2 triệu", prior);

        assertEquals(0, criteria.maxPrice().compareTo(BigDecimal.valueOf(2_000_000)));
        assertEquals("dai hoc quy nhon", criteria.locationText());
        assertTrue(criteria.locationRequested());
        assertTrue(criteria.amenities().contains("AIR_CONDITIONER"));
    }

    // --- Bộ test trích xuất tiêu chí theo yêu cầu (giá / khoảng cách / diện tích / tiện ích) ---

    @Test
    void neverConfusesMaxPricePhrasesWithMinPrice() {
        for (String query : new String[] {
                "phòng không quá 3 triệu",
                "phòng nhỏ hơn 3 triệu",
                "phòng ít hơn 3 triệu",
                "phòng rẻ hơn 3 triệu",
                "phòng dưới 3 triệu",
                "phòng tối đa 3 triệu",
                "phòng không cao hơn 3 triệu"}) {
            SearchCriteria criteria = extract(query);
            assertNull(criteria.minPrice(), query);
            assertNotNullMin(criteria.maxPrice(), BigDecimal.valueOf(3_000_000), query);
        }
    }

    @Test
    void extractsMinPricePhrasesCorrectly() {
        for (String query : new String[] {
                "phòng trên 3 triệu",
                "phòng hơn 3 triệu",
                "phòng lớn hơn 3 triệu",
                "phòng ít nhất 3 triệu",
                "phòng tối thiểu 3 triệu",
                "phòng cao hơn 3 triệu"}) {
            SearchCriteria criteria = extract(query);
            assertNull(criteria.maxPrice(), query);
            assertNotNullMin(criteria.minPrice(), BigDecimal.valueOf(3_000_000), query);
        }
    }

    @Test
    void extractsExplicitPriceRange() {
        SearchCriteria criteria = extract("phòng từ 2 đến 4 triệu");
        assertEquals(0, criteria.minPrice().compareTo(BigDecimal.valueOf(2_000_000)));
        assertEquals(0, criteria.maxPrice().compareTo(BigDecimal.valueOf(4_000_000)));
    }

    @Test
    void extractsApproxPriceAsBudget() {
        SearchCriteria criteria = extract("phòng khoảng 2,5 triệu");
        assertEquals(0, criteria.maxPrice().compareTo(BigDecimal.valueOf(2_500_000)));
        assertNull(criteria.minPrice());
    }

    @Test
    void extractsGroupedThousandsPrice() {
        SearchCriteria criteria = extract("phòng dưới 3.000.000");
        assertNull(criteria.minPrice());
        assertEquals(0, criteria.maxPrice().compareTo(BigDecimal.valueOf(3_000_000)));
    }

    @Test
    void extractsRadiusFromKmAndCaySoIncludingNegatedMaxDistance() {
        assertEquals(5.0, extract("phòng trong bán kính 5 km").radiusKm());
        SearchCriteria byCaySo = extract("phòng gần trường khoảng 2 cây số ");
        assertEquals(2.0, byCaySo.radiusKm());
        assertEquals("truong", byCaySo.locationText());
        SearchCriteria limit = extract("cách trường không quá 3 km");
        assertEquals(3.0, limit.radiusKm());
        assertEquals("truong", limit.locationText());
    }

    @Test
    void nearestPhraseSortsByDistanceWithoutInventingRadius() {
        SearchCriteria criteria = extract("phòng càng gần trường càng tốt");
        assertEquals("NEAREST", criteria.sort());
        assertNull(criteria.radiusKm());
        assertTrue(criteria.locationRequested());
        assertEquals("truong", criteria.locationText());
    }

    @Test
    void approximateAreaBecomesBandNotHardMin() {
        SearchCriteria criteria = extract("phòng khoảng 20m2");
        assertEquals(0, criteria.minArea().compareTo(BigDecimal.valueOf(17.0)));
        assertEquals(0, criteria.maxArea().compareTo(BigDecimal.valueOf(23.0)));
    }

    @Test
    void areaRangeAndUpperLowerKeywords() {
        SearchCriteria range = extract("diện tích từ 20 đến 30m2");
        assertEquals(0, range.minArea().compareTo(BigDecimal.valueOf(20)));
        assertEquals(0, range.maxArea().compareTo(BigDecimal.valueOf(30)));

        SearchCriteria above = extract("phòng rộng trên 30m2");
        assertEquals(0, above.minArea().compareTo(BigDecimal.valueOf(30)));
        assertNull(above.maxArea());
    }

    @Test
    void doesNotConfuseDistanceInMetersWithArea() {
        SearchCriteria criteria = extract("phòng cách trường 5 mét");
        assertNull(criteria.minArea());
        assertNull(criteria.maxArea());
    }

    @Test
    void mapsAllRequiredAmenityPhrases() {
        assertTrue(extract("phòng có máy lạnh").amenities().contains("AIR_CONDITIONER"));
        assertTrue(extract("phòng có điều hòa").amenities().contains("AIR_CONDITIONER"));
        assertTrue(extract("phòng có nhà vệ sinh riêng").amenities().contains("PRIVATE_BATHROOM"));
        assertTrue(extract("phòng có chỗ để xe").amenities().contains("PARKING"));
        assertTrue(extract("phòng có ban công").amenities().contains("BALCONY"));
        assertTrue(extract("phòng có nội thất cơ bản").amenities().contains("FURNISHED"));
    }

    @Test
    void extractsFullCombinedSentence() {
        SearchCriteria criteria = extract(
                "Tôi muốn tìm phòng trọ gần Đại học Quy Nhơn khoảng 5km, giá dưới 3 triệu, "
                        + "có máy lạnh, nhà vệ sinh riêng.");
        assertEquals(5.0, criteria.radiusKm());
        assertEquals(0, criteria.maxPrice().compareTo(BigDecimal.valueOf(3_000_000)));
        assertNull(criteria.minPrice());
        assertTrue(criteria.amenities().contains("AIR_CONDITIONER"));
        assertTrue(criteria.amenities().contains("PRIVATE_BATHROOM"));
        assertTrue(criteria.locationRequested());
    }

    @Test
    void nearestWithPlaceBetweenGanAndNhatStillSortsByDistance() {
        SearchCriteria criteria = extract("phòng gần Đại học Quy Nhơn nhất");
        assertEquals("NEAREST", criteria.sort());
        assertNull(criteria.radiusKm());
    }

    @Test
    void prepositionInsideAnotherWordDoesNotCorruptLocation() {
        // "o" (ở) từng khớp bên trong "phong" khiến địa điểm bị cắt thành "ng".
        SearchCriteria criteria = extract("phòng ở Hà Nội dưới 1 triệu");
        assertEquals("ha noi", criteria.locationText());
        assertTrue(criteria.locationRequested());
        assertEquals(0, criteria.maxPrice().compareTo(BigDecimal.valueOf(1_000_000)));
    }

    @Test
    void comparatorLeftoversDoNotBecomeKeyword() {
        SearchCriteria radius = extract("phòng cách Đại học Quy Nhơn không quá 3 km");
        assertEquals(3.0, radius.radiusKm());
        org.junit.jupiter.api.Assertions.assertNotEquals("qua", radius.keyword());

        SearchCriteria area = extract("phòng rộng trên 30m2");
        assertEquals(0, area.minArea().compareTo(BigDecimal.valueOf(30)));
        org.junit.jupiter.api.Assertions.assertNotEquals("rong", area.keyword());
    }

    private void assertNotNullMin(BigDecimal value, BigDecimal expected, String message) {
        org.junit.jupiter.api.Assertions.assertNotNull(value, message);
        assertEquals(0, value.compareTo(expected), message);
    }
}
