package rentalhub_be.ai.geocoding;

import java.net.URI;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;
import rentalhub_be.ai.config.AiSearchProperties;
import rentalhub_be.ai.model.GeoPoint;
import rentalhub_be.ai.nlu.VietnameseTextNormalizer;
import rentalhub_be.entities.GeocodingCache;
import rentalhub_be.repository.GeocodingCacheRepository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Tra cứu toạ độ thật cho địa điểm người dùng nhắc tới.
 *
 * <p>Thứ tự: (1) bảng {@code GeocodingCache} đã seed các điểm tham chiếu xác minh (OSM);
 * (2) nếu bật external geocoder, gọi Photon/komoot và cache lại. Không bao giờ bịa toạ độ:
 * không tìm thấy thì trả {@link Optional#empty()} và tầng tìm kiếm sẽ công bố giới hạn
 * "khoảng cách chỉ tương đối".</p>
 */
@Service
public class GeocodingService {

    private static final Logger logger = LoggerFactory.getLogger(GeocodingService.class);

    private final GeocodingCacheRepository repository;
    private final JsonMapper jsonMapper;
    private final boolean externalEnabled;
    private final String baseUrl;
    private final int cacheTtlDays;
    private final int maxRetries;
    private final long retryBackoffMs;
    private final RestClient restClient;

    public GeocodingService(
            GeocodingCacheRepository repository,
            JsonMapper jsonMapper,
            AiSearchProperties properties,
            @Value("${ai.geocoding.user-agent:RentalHub-AI-Search/1.0}") String userAgent) {
        this.repository = repository;
        this.jsonMapper = jsonMapper;
        this.externalEnabled = properties.geocodingExternalEnabled();
        this.baseUrl = properties.geocodingBaseUrl();
        this.cacheTtlDays = properties.geocodingCacheTtlDays();
        this.maxRetries = Math.max(0, properties.geocodingMaxRetries());
        this.retryBackoffMs = Math.max(0, properties.geocodingRetryBackoffMs());

        Duration timeout = Duration.ofMillis(properties.geocodingTimeoutMs());
        var requestFactory = new org.springframework.http.client.JdkClientHttpRequestFactory(
                java.net.http.HttpClient.newBuilder().connectTimeout(timeout).build());
        requestFactory.setReadTimeout(timeout);
        this.restClient = RestClient.builder()
                .requestFactory(requestFactory)
                .defaultHeader(HttpHeaders.USER_AGENT, userAgent)
                .build();
    }

    /** Tra toạ độ cho một cụm địa điểm (đã hoặc chưa bỏ dấu đều được). */
    @Transactional
    public Optional<GeoPoint> resolve(String locationText) {
        if (locationText == null || locationText.isBlank()) {
            return Optional.empty();
        }
        String normalized = canonicalKnownPlace(locationText);
        if (normalized.isEmpty()) {
            return Optional.empty();
        }

        // The seed stores the university reference explicitly; resolve the common natural
        // language forms before a city-wide soft cache match can return the wrong center.
        if (normalized.matches(".*\\b(dai hoc|dh|truong dai hoc) quy nhon\\b.*")) {
            normalized = "dai hoc quy nhon";
        }

        Optional<GeocodingCache> exact = repository.findByQueryKey(normalized);
        if (exact.isPresent()) {
            GeocodingCache entry = exact.get();
            if (!isExpired(entry)) {
                return Optional.of(toGeoPoint(entry));
            }
            // Hết hạn: thử làm mới. Nếu gọi ngoài thất bại (mất mạng/429/5xx/timeout) thì
            // VẪN dùng giá trị cũ thay vì coi là "không tìm thấy" — lỗi tạm thời không bao
            // giờ biến một địa điểm đã biết thành not-found vĩnh viễn.
            if (externalEnabled) {
                Optional<GeoPoint> refreshed = externalResolve(locationText, normalized);
                if (refreshed.isPresent()) {
                    return refreshed;
                }
            }
            return Optional.of(toGeoPoint(entry));
        }

        // Thử khớp mềm: khoá cache xuất hiện trong cụm địa điểm hoặc ngược lại.
        Optional<GeocodingCache> soft = findSoftMatch(normalized);
        if (soft.isPresent()) {
            return Optional.of(toGeoPoint(soft.get()));
        }

        if (!externalEnabled) {
            return Optional.empty();
        }
        return externalResolve(locationText, normalized);
    }

    /** Bản ghi cache đã quá TTL (chỉ áp dụng khi cấu hình TTL > 0 và có FetchedAt). */
    private boolean isExpired(GeocodingCache entry) {
        if (cacheTtlDays <= 0 || entry.getFetchedAt() == null) {
            return false;
        }
        return entry.getFetchedAt().isBefore(LocalDateTime.now().minusDays(cacheTtlDays));
    }

    /**
     * Dò địa điểm đã biết xuất hiện trong câu hỏi (không phụ thuộc dấu/khoảng trắng).
     * Trả về chính {@code DisplayName} để giữ ngữ cảnh dễ đọc.
     */
    @Transactional(readOnly = true)
    public Optional<String> detectKnownPlace(String normalizedQuery) {
        if (normalizedQuery == null || normalizedQuery.isBlank()) {
            return Optional.empty();
        }
        String haystack = VietnameseTextNormalizer.normalize(normalizedQuery).replace(" ", "");
        if (haystack.contains("daihocquynhon") || haystack.contains("dhquynhon")) {
            return Optional.of("Đại học Quy Nhơn");
        }
        GeocodingCache best = null;
        String bestKey = null;
        for (GeocodingCache entry : repository.findAll()) {
            String key = entry.getQueryKey() == null
                    ? VietnameseTextNormalizer.normalizeKey(entry.getQueryText())
                    : entry.getQueryKey().replace(" ", "");
            if (key.length() < 4 || !haystack.contains(key)) {
                continue;
            }
            if (bestKey == null || key.length() > bestKey.length()) {
                best = entry;
                bestKey = key;
            }
        }
        if (best == null) {
            return Optional.empty();
        }
        // Trả về cụm địa điểm gốc: ưu tiên QueryText để phản hồi dễ đọc.
        String text = best.getQueryText() != null && !best.getQueryText().isBlank()
                ? best.getQueryText()
                : best.getDisplayName();
        return Optional.of(text);
    }

    private String canonicalKnownPlace(String locationText) {
        String normalized = VietnameseTextNormalizer.normalize(locationText);
        String compact = normalized.replace(" ", "");
        if (compact.contains("daihocquynhon") || compact.contains("dhquynhon")) return "dai hoc quy nhon";
        return normalized;
    }

    private Optional<GeocodingCache> findSoftMatch(String normalized) {
        String needle = normalized.replace(" ", "");
        if (needle.length() < 4) {
            return Optional.empty();
        }
        GeocodingCache best = null;
        String bestKey = null;
        for (GeocodingCache entry : repository.findAll()) {
            String key = entry.getQueryKey() == null
                    ? VietnameseTextNormalizer.normalizeKey(entry.getQueryText())
                    : entry.getQueryKey().replace(" ", "");
            if (key.length() < 4) {
                continue;
            }
            // Khớp hai chiều với ngưỡng độ dài để tránh khớp quá ngắn.
            boolean matches = needle.contains(key) || (needle.length() >= 4 && key.contains(needle));
            if (!matches) {
                continue;
            }
            if (bestKey == null || key.length() > bestKey.length()) {
                best = entry;
                bestKey = key;
            }
        }
        return Optional.ofNullable(best);
    }

    private Optional<GeoPoint> externalResolve(String locationText, String normalized) {
        URI uri = buildUri(locationText);
        if (uri == null) {
            return Optional.empty();
        }
        String body = fetchWithRetry(uri, locationText);
        if (body == null || body.isBlank()) {
            // Thất bại tạm thời (mạng/429/5xx/timeout) hoặc không có kết quả: KHÔNG cache.
            return Optional.empty();
        }

        try {
            JsonNode root = jsonMapper.readTree(body);
            JsonNode feature = chooseFeature(root.path("features"));
            if (feature == null) {
                return Optional.empty();
            }
            JsonNode coordinates = feature.path("geometry").path("coordinates");
            if (!coordinates.isArray() || coordinates.size() < 2) {
                return Optional.empty();
            }
            double longitude = coordinates.get(0).asDouble();
            double latitude = coordinates.get(1).asDouble();
            if (!validCoordinates(latitude, longitude)) {
                return Optional.empty();
            }

            JsonNode props = feature.path("properties");
            String displayName = buildDisplayName(props, locationText);
            String extent = feature.path("properties").path("extent").toString();
            if (extent == null || extent.isBlank() || extent.equals("[]")) {
                extent = null;
            }

            GeocodingCache cache = new GeocodingCache();
            cache.setQueryKey(normalized);
            cache.setQueryText(locationText);
            cache.setLatitude(java.math.BigDecimal.valueOf(latitude));
            cache.setLongitude(java.math.BigDecimal.valueOf(longitude));
            cache.setDisplayName(truncate(displayName, 500));
            cache.setSource("OSM");
            cache.setExtentBbox(truncate(extent, 500));
            repository.save(cache);

            return Optional.of(new GeoPoint(latitude, longitude, displayName, "OSM",
                    parseBbox(extent)));
        } catch (Exception exception) {
            logger.warn("[AI-Geocoding] Không tra được toạ độ cho '{}': {}",
                    locationText, exception.getMessage());
            return Optional.empty();
        }
    }

    /**
     * Gọi geocoder ngoài với retry/backoff cho lỗi tạm thời (mạng, timeout, HTTP 429, 5xx).
     * Trả {@code null} khi hết lượt thử hoặc gặp lỗi không thể thử lại (4xx khác 429).
     */
    private String fetchWithRetry(URI uri, String locationText) {
        int attempts = maxRetries + 1;
        long backoff = retryBackoffMs;
        for (int attempt = 1; attempt <= attempts; attempt++) {
            try {
                return restClient.get().uri(uri).retrieve().body(String.class);
            } catch (RestClientResponseException exception) {
                int status = exception.getStatusCode().value();
                boolean retryable = status == 429 || status >= 500;
                if (!retryable || attempt == attempts) {
                    logger.warn("[AI-Geocoding] HTTP {} khi tra '{}' (lần {}/{})",
                            status, locationText, attempt, attempts);
                    return null;
                }
                logger.warn("[AI-Geocoding] HTTP {} khi tra '{}' — thử lại sau {}ms",
                        status, locationText, backoff);
            } catch (ResourceAccessException exception) {
                if (attempt == attempts) {
                    logger.warn("[AI-Geocoding] Lỗi mạng/timeout khi tra '{}' (lần {}/{}): {}",
                            locationText, attempt, attempts, exception.getMessage());
                    return null;
                }
                logger.warn("[AI-Geocoding] Lỗi mạng/timeout khi tra '{}' — thử lại sau {}ms",
                        locationText, backoff);
            } catch (Exception exception) {
                logger.warn("[AI-Geocoding] Lỗi không mong đợi khi tra '{}': {}",
                        locationText, exception.getMessage());
                return null;
            }
            if (!sleepBackoff(backoff)) {
                return null;
            }
        }
        return null;
    }

    private boolean sleepBackoff(long backoffMs) {
        if (backoffMs <= 0) {
            return true;
        }
        try {
            Thread.sleep(backoffMs);
            return true;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /**
     * Chọn kết quả geocode đáng tin nhất thay vì mù quáng lấy kết quả đầu tiên: ưu tiên bản ghi
     * ở Việt Nam (phạm vi sản phẩm), bỏ qua toạ độ (0,0)/ngoài miền hợp lệ.
     */
    private JsonNode chooseFeature(JsonNode features) {
        if (features == null || !features.isArray() || features.isEmpty()) {
            return null;
        }
        JsonNode fallback = null;
        for (JsonNode feature : features) {
            JsonNode coordinates = feature.path("geometry").path("coordinates");
            if (!coordinates.isArray() || coordinates.size() < 2) {
                continue;
            }
            double latitude = coordinates.get(1).asDouble();
            double longitude = coordinates.get(0).asDouble();
            if (!validCoordinates(latitude, longitude)) {
                continue;
            }
            if (fallback == null) {
                fallback = feature;
            }
            if (isVietnam(feature.path("properties"))) {
                return feature;
            }
        }
        return fallback;
    }

    private boolean isVietnam(JsonNode props) {
        String countryCode = props.path("countrycode").asString("").trim();
        if ("vn".equalsIgnoreCase(countryCode)) {
            return true;
        }
        String country = props.path("country").asString("").toLowerCase(java.util.Locale.ROOT);
        return country.contains("viet") || country.contains("việt");
    }

    private boolean validCoordinates(double latitude, double longitude) {
        if (latitude == 0 && longitude == 0) {
            return false;
        }
        return latitude >= -90 && latitude <= 90 && longitude >= -180 && longitude <= 180;
    }

    private static final Set<String> SUPPORTED_LANGS = Set.of("default", "de", "en", "fr");
    /** Ngôn ngữ yêu cầu cho geocoder ngoài; dùng giá trị được hỗ trợ để tránh HTTP 400. */
    private static final String GEOCODING_LANG = "en";

    /**
     * URL geocoding với tham số đã mã hoá UTF-8; trả {@code null} nếu base URL không hợp lệ.
     */
    private URI buildUri(String locationText) {
        try {
            return UriComponentsBuilder.fromUriString(baseUrl)
                    .queryParam("q", locationText)
                    .queryParam("limit", 5)
                    .queryParam("lang", SUPPORTED_LANGS.contains(GEOCODING_LANG) ? GEOCODING_LANG : "default")
                    .build()
                    .encode()
                    .toUri();
        } catch (Exception exception) {
            logger.warn("[AI-Geocoding] Base URL không hợp lệ '{}': {}", baseUrl, exception.getMessage());
            return null;
        }
    }

    private String buildDisplayName(JsonNode props, String fallback) {
        StringBuilder builder = new StringBuilder();
        appendPart(builder, props.path("name").asString(null));
        appendPart(builder, props.path("street").asString(null));
        appendPart(builder, props.path("district").asString(null));
        appendPart(builder, props.path("city").asString(null));
        appendPart(builder, props.path("state").asString(null));
        String joined = builder.toString();
        if (joined.isBlank()) {
            return fallback;
        }
        return joined;
    }

    private void appendPart(StringBuilder builder, String value) {
        if (value == null || value.isBlank()) {
            return;
        }
        if (builder.length() > 0) {
            builder.append(", ");
        }
        builder.append(value);
    }

    private String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max);
    }

    private GeoPoint toGeoPoint(GeocodingCache entry) {
        return new GeoPoint(
                entry.getLatitude().doubleValue(),
                entry.getLongitude().doubleValue(),
                entry.getDisplayName(),
                entry.getSource(),
                parseBbox(entry.getExtentBbox()));
    }

    /** Đọc hộp bao OSM "[w, n, e, s]", trả chuẩn hoá [w, s, e, n]; lỗi → null. */
    private double[] parseBbox(String extentBbox) {
        if (extentBbox == null || extentBbox.isBlank()) {
            return null;
        }
        try {
            JsonNode node = jsonMapper.readTree(extentBbox);
            if (!node.isArray() || node.size() != 4) {
                return null;
            }
            // Photon/OSM extent có thứ tự [west, north, east, south], không phải
            // [west, south, east, north]. Chuẩn hoá vĩ độ để cả cache seed lẫn API đều dùng chung.
            double west = node.get(0).asDouble();
            double latitudeA = node.get(1).asDouble();
            double east = node.get(2).asDouble();
            double latitudeB = node.get(3).asDouble();
            double south = Math.min(latitudeA, latitudeB);
            double north = Math.max(latitudeA, latitudeB);
            boolean valid = east > west && validCoordinates(south, west)
                    && validCoordinates(north, east);
            return valid ? new double[]{west, south, east, north} : null;
        } catch (Exception exception) {
            return null;
        }
    }

    /** Danh sách địa điểm đã cache — phục vụ gợi ý/tài liệu. */
    @Transactional(readOnly = true)
    public List<GeoPoint> cachedPlaces() {
        return repository.findAll().stream().map(this::toGeoPoint).toList();
    }
}
