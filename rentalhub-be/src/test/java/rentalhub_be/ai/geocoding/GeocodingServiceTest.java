package rentalhub_be.ai.geocoding;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import rentalhub_be.ai.config.AiSearchProperties;
import rentalhub_be.ai.model.GeoPoint;
import rentalhub_be.ai.support.AiTestProperties;
import rentalhub_be.entities.GeocodingCache;
import rentalhub_be.repository.GeocodingCacheRepository;
import tools.jackson.databind.json.JsonMapper;

/**
 * Kiểm thử tra cứu toạ độ ở chế độ ngoại tuyến (external geocoder TẮT — mặc định an toàn):
 * cache trúng, cache hết hạn vẫn dùng được, và không tìm thấy thì trả rỗng (không bịa toạ độ).
 */
class GeocodingServiceTest {

    private GeocodingCacheRepository repository;
    private GeocodingService geocodingService;

    @BeforeEach
    void setUp() {
        repository = mock(GeocodingCacheRepository.class);
        when(repository.findAll()).thenReturn(List.of());
        AiSearchProperties properties = AiTestProperties.defaults();
        geocodingService = new GeocodingService(
                repository, JsonMapper.builder().build(), properties, "test-agent");
    }

    @Test
    void returnsCachedCoordinatesWithoutExternalCall() {
        GeocodingCache entry = cacheEntry("dai hoc quy nhon", "Đại học Quy Nhơn",
                13.7593966, 109.2172639, LocalDateTime.now().minusDays(1));
        when(repository.findByQueryKey("dai hoc quy nhon")).thenReturn(Optional.of(entry));

        Optional<GeoPoint> result = geocodingService.resolve("Đại học Quy Nhơn");

        assertTrue(result.isPresent());
        assertEquals(13.7593966, result.get().latitude(), 1e-6);
        assertEquals(109.2172639, result.get().longitude(), 1e-6);
    }

    @Test
    void normalizesOsmExtentWithNorthBeforeSouth() {
        GeocodingCache entry = cacheEntry("ho chi minh", "Hồ Chí Minh",
                10.7737261, 106.7166008, LocalDateTime.now().minusDays(1));
        entry.setExtentBbox("[105.9769387,11.5015885,108.4311207,8.3456879]");
        when(repository.findByQueryKey("ho chi minh")).thenReturn(Optional.of(entry));

        GeoPoint point = geocodingService.resolve("Hồ Chí Minh").orElseThrow();

        assertArrayEquals(new double[]{105.9769387, 8.3456879, 108.4311207, 11.5015885},
                point.bbox(), 1e-7);
    }

    @Test
    void keepsUsingExpiredCacheWhenExternalDisabled() {
        // FetchedAt cũ hơn TTL (30 ngày) và external TẮT: vẫn trả toạ độ đã biết, KHÔNG báo rỗng.
        GeocodingCache entry = cacheEntry("dai hoc quy nhon", "Đại học Quy Nhơn",
                13.7593966, 109.2172639, LocalDateTime.now().minusDays(90));
        when(repository.findByQueryKey("dai hoc quy nhon")).thenReturn(Optional.of(entry));

        Optional<GeoPoint> result = geocodingService.resolve("Đại học Quy Nhơn");

        assertTrue(result.isPresent());
    }

    @Test
    void returnsEmptyForUnknownPlaceWhenExternalDisabled() {
        when(repository.findByQueryKey(anyString())).thenReturn(Optional.empty());

        Optional<GeoPoint> result = geocodingService.resolve("một nơi hoàn toàn xa lạ");

        assertTrue(result.isEmpty());
    }

    private GeocodingCache cacheEntry(String key, String text, double lat, double lng,
            LocalDateTime fetchedAt) {
        GeocodingCache entry = new GeocodingCache();
        entry.setQueryKey(key);
        entry.setQueryText(text);
        entry.setLatitude(BigDecimal.valueOf(lat));
        entry.setLongitude(BigDecimal.valueOf(lng));
        entry.setDisplayName(text);
        entry.setSource("OSM");
        entry.setFetchedAt(fetchedAt);
        return entry;
    }
}
