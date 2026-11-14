package rentalhub_be.ai.chat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import rentalhub_be.ai.model.SearchCriteria;
import rentalhub_be.ai.nlu.VietnamesePriceParser;
import rentalhub_be.ai.nlu.VietnameseTextNormalizer;

/**
 * Chốt chặn chống bịa đặt cho kế hoạch do LLM đề xuất.
 *
 * <p>LLM được phép hiểu ngôn ngữ, nhưng KHÔNG được tự tạo ngưỡng giá/diện tích/bán kính không
 * xuất hiện trong câu người dùng (hoặc không có trong trạng thái trước đó khi đang sửa tiêu chí).
 * Địa điểm phải xuất hiện trong câu (kể cả viết tắt) hoặc được kế thừa hợp lệ. Tiện ích phải
 * nằm trong danh mục thật của hệ thống.</p>
 */
public final class CriteriaGuard {

    private static final BigDecimal MAX_MONEY = new BigDecimal("100000000000");
    private static final BigDecimal MAX_AREA = new BigDecimal("10000");
    private static final int MAX_LOCATION_LENGTH = 120;
    private static final int MAX_KEYWORD_LENGTH = 120;

    private static final Pattern AREA_EVIDENCE = Pattern.compile(
            "(?<![\\w])(\\d+(?:[.,]\\d+)?)\\s*(?:m2|m\\^2|met\\s*vuong|mv)(?![\\w])");
    private static final Pattern RADIUS_EVIDENCE = Pattern.compile(
            "(?<![\\w])(\\d+(?:[.,]\\d+)?)\\s*(km|kilo\\s*met|ki\\s*lo\\s*met|cay\\s*so|m)(?![\\w])");

    private static final Set<String> VALID_SORTS = Set.of(
            "RELEVANCE", "PRICE_ASC", "PRICE_DESC", "AREA_ASC", "AREA_DESC", "NEWEST", "NEAREST");

    private static final Set<String> GENERIC_TOKENS = Set.of(
            "thanh", "pho", "tp", "tinh", "quan", "huyen", "xa", "phuong", "duong",
            "mien", "vung", "khu", "vuc", "dia", "diem", "vi", "tri", "gan", "day",
            "trung", "tam", "nao", "dau", "gi", "sao");

    /** Viết tắt địa danh phổ biến của người Việt. */
    private static final Map<String, String> LOCATION_ALIASES = Map.ofEntries(
            Map.entry("hcm", "ho chi minh"),
            Map.entry("tphcm", "ho chi minh"),
            Map.entry("tp hcm", "ho chi minh"),
            Map.entry("sai gon", "ho chi minh"),
            Map.entry("sg", "ho chi minh"),
            Map.entry("hn", "ha noi"),
            Map.entry("dn", "da nang"),
            Map.entry("hp", "hai phong"),
            Map.entry("ct", "can tho"),
            Map.entry("qn", "quy nhon"));

    private static final Set<String> SOFT_PRICE_WORDS = Set.of(
            "re", "gia", "re tien", "gia re", "binh dan", "sinh vien", "hoc sinh",
            "tiet kiem", "vua", "tui", "tien", "cao", "cap", "sang", "trong", "vip",
            "nhat", "hon", "thap", "dat");
    private static final Set<String> SEARCH_FILLER_WORDS = Set.of(
            "tim", "kiem", "tro", "phong", "thue", "can", "muon", "cho", "toi", "minh",
            "o", "tai", "khu", "vuc", "gan", "doi", "lai", "giup", "voi", "nha");

    private CriteriaGuard() {
    }

    /** Trả về kế hoạch đã loại bỏ mọi giá trị không có bằng chứng trong câu/trạng thái trước. */
    public static ChatPlan sanitize(String message, SearchCriteria prior, ChatPlan plan,
            Set<String> amenityCodes) {
        if (plan == null) {
            return null;
        }
        SearchCriteria safePrior = prior == null ? new SearchCriteria() : prior;
        String normalizedMessage = VietnameseTextNormalizer.normalize(message);
        boolean modify = plan.intent() == ChatIntent.MODIFY_SEARCH;

        PriceEvidence priceEvidence = priceEvidence(message);
        Set<BigDecimal> areaEvidence = areaValues(normalizedMessage);
        List<Double> radiusEvidence = radiusValues(normalizedMessage);

        BigDecimal minPrice = allowMoney(plan.minPrice(), true, priceEvidence,
                modify ? safePrior.minPrice() : null);
        BigDecimal maxPrice = allowMoney(plan.maxPrice(), false, priceEvidence,
                modify ? safePrior.maxPrice() : null);
        BigDecimal minArea = allowArea(plan.minArea(), areaEvidence, modify ? safePrior.minArea() : null);
        BigDecimal maxArea = allowArea(plan.maxArea(), areaEvidence, modify ? safePrior.maxArea() : null);
        Double radiusKm = allowRadius(plan.radiusKm(), radiusEvidence, modify ? safePrior.radiusKm() : null);

        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            minPrice = null;
            maxPrice = null;
        }
        if (minArea != null && maxArea != null && minArea.compareTo(maxArea) > 0) {
            minArea = null;
            maxArea = null;
        }

        String location = allowLocation(normalizedMessage, plan.location(),
                modify ? safePrior.locationText() : null);
        String keyword = cleanKeyword(plan.keyword(), location);
        List<String> amenities = cleanAmenities(plan.amenities(), amenityCodes);
        String sort = plan.sort() != null && VALID_SORTS.contains(plan.sort()) ? plan.sort() : null;

        return new ChatPlan(plan.intent(), plan.inScope(), plan.rewrittenQuery(), location, keyword,
                minPrice, maxPrice, minArea, maxArea, amenities, radiusKm, sort, plan.directReply());
    }

    // ── Bằng chứng số liệu ───────────────────────────────────────────────────────────────────

    /** Vai trò của từng con số giá trong câu: chỉ cho phép đúng vai trò, không đảo trần thành sàn. */
    private record PriceEvidence(BigDecimal min, BigDecimal max) {

        boolean allowsMin(BigDecimal value) {
            return value != null && min != null && value.compareTo(min) == 0;
        }

        boolean allowsMax(BigDecimal value) {
            return value != null && max != null && value.compareTo(max) == 0;
        }
    }

    private static PriceEvidence priceEvidence(String message) {
        String normalized = VietnamesePriceParser.normalizeGroupedAmounts(
                VietnameseTextNormalizer.normalizeForExtraction(message));
        return VietnamesePriceParser.parse(normalized)
                .map(clause -> switch (clause.kind()) {
                    case RANGE -> new PriceEvidence(clause.min(), clause.max());
                    case MIN -> new PriceEvidence(clause.min(), null);
                    case MAX, APPROX, BARE -> new PriceEvidence(null, clause.max());
                })
                .orElseGet(() -> new PriceEvidence(null, null));
    }

    private static Set<BigDecimal> areaValues(String normalizedMessage) {
        Set<BigDecimal> values = new LinkedHashSet<>();
        Matcher matcher = AREA_EVIDENCE.matcher(normalizedMessage);
        while (matcher.find()) {
            try {
                values.add(new BigDecimal(matcher.group(1).replace(',', '.')));
            } catch (NumberFormatException ignored) {
                // Bỏ qua số không đọc được; không có bằng chứng thì không cho dùng.
            }
        }
        return values;
    }

    private static List<Double> radiusValues(String normalizedMessage) {
        List<Double> values = new ArrayList<>();
        Matcher matcher = RADIUS_EVIDENCE.matcher(normalizedMessage);
        while (matcher.find()) {
            try {
                values.add(Double.parseDouble(matcher.group(1).replace(',', '.')));
            } catch (NumberFormatException ignored) {
                // Bỏ qua số không đọc được.
            }
        }
        return values;
    }

    private static BigDecimal allowMoney(BigDecimal value, boolean minRole, PriceEvidence evidence,
            BigDecimal inherited) {
        if (value == null || value.signum() < 0 || value.compareTo(MAX_MONEY) > 0) {
            return null;
        }
        boolean matchesEvidence = minRole ? evidence.allowsMin(value) : evidence.allowsMax(value);
        if (matchesEvidence) {
            return value;
        }
        return inherited != null && value.compareTo(inherited) == 0 ? value : null;
    }

    private static BigDecimal allowArea(BigDecimal value, Set<BigDecimal> evidence, BigDecimal inherited) {
        if (value == null || value.signum() <= 0 || value.compareTo(MAX_AREA) > 0) {
            return null;
        }
        if (evidence.stream().anyMatch(candidate -> candidate.compareTo(value) == 0)) {
            return value;
        }
        return inherited != null && value.compareTo(inherited) == 0 ? value : null;
    }

    private static Double allowRadius(Double value, List<Double> evidence, Double inherited) {
        if (value == null || !Double.isFinite(value) || value <= 0) {
            return null;
        }
        if (evidence.stream().anyMatch(candidate -> Double.compare(candidate, value) == 0)) {
            return value;
        }
        return inherited != null && Double.compare(value, inherited) == 0 ? value : null;
    }

    // ── Địa điểm ─────────────────────────────────────────────────────────────────────────────

    private static String allowLocation(String normalizedMessage, String location, String inherited) {
        if (location == null || location.isBlank()) {
            return null;
        }
        String trimmed = location.trim();
        if (trimmed.length() > MAX_LOCATION_LENGTH) {
            return null;
        }
        String normalizedLocation = VietnameseTextNormalizer.normalize(trimmed);
        if (normalizedLocation.isBlank() || isGenericLocation(normalizedLocation)) {
            return null;
        }
        String coreLocation = coreLocation(normalizedLocation);
        String canonical = LOCATION_ALIASES.getOrDefault(coreLocation, coreLocation);
        if (VietnameseTextNormalizer.containsPhrase(normalizedMessage, normalizedLocation)
                || VietnameseTextNormalizer.containsPhrase(normalizedMessage, coreLocation)
                || VietnameseTextNormalizer.containsPhrase(normalizedMessage, canonical)) {
            return trimmed;
        }
        for (Map.Entry<String, String> alias : LOCATION_ALIASES.entrySet()) {
            if (canonical.equals(alias.getValue())
                    && VietnameseTextNormalizer.containsPhrase(normalizedMessage, alias.getKey())) {
                return trimmed;
            }
        }
        if (inherited != null) {
            String inheritedCore = coreLocation(VietnameseTextNormalizer.normalize(inherited));
            String inheritedCanonical = LOCATION_ALIASES.getOrDefault(inheritedCore, inheritedCore);
            if (canonical.equals(inheritedCanonical)) {
                return trimmed;
            }
        }
        return null;
    }

    /** Bỏ tiền tố hành chính để so khớp ("thành phố Hồ Chí Minh" → "ho chi minh"). */
    private static String coreLocation(String normalizedLocation) {
        String value = normalizedLocation.trim();
        value = value.replaceFirst("^(thanh\\s+pho|tp\\.?|tinh)\\s+", "");
        return value.trim();
    }

    private static boolean isGenericLocation(String normalizedLocation) {
        List<String> tokens = VietnameseTextNormalizer.tokens(normalizedLocation);
        return tokens.isEmpty() || tokens.stream().allMatch(GENERIC_TOKENS::contains);
    }

    // ── Từ khoá & tiện ích ───────────────────────────────────────────────────────────────────

    private static String cleanKeyword(String keyword, String location) {
        if (keyword == null || keyword.isBlank()) {
            return null;
        }
        String cleaned = VietnameseTextNormalizer.normalize(keyword);
        if (location != null) {
            for (String token : VietnameseTextNormalizer.tokens(location)) {
                cleaned = cleaned.replaceAll("(?<![\\w])" + Pattern.quote(token) + "(?![\\w])", " ");
            }
        }
        cleaned = cleaned.replaceAll("\\s+", " ").trim();
        if (cleaned.isBlank()) {
            return null;
        }
        cleaned = java.util.Arrays.stream(cleaned.split(" "))
                .filter(token -> !SEARCH_FILLER_WORDS.contains(token))
                .collect(java.util.stream.Collectors.joining(" "));
        cleaned = cleaned.trim();
        if (cleaned.isBlank()) {
            return null;
        }
        List<String> tokens = VietnameseTextNormalizer.tokens(cleaned);
        if (tokens.stream().allMatch(SOFT_PRICE_WORDS::contains)) {
            return null;
        }
        return cleaned.length() <= MAX_KEYWORD_LENGTH
                ? cleaned : cleaned.substring(0, MAX_KEYWORD_LENGTH).trim();
    }

    private static List<String> cleanAmenities(List<String> amenities, Set<String> amenityCodes) {
        if (amenities == null || amenities.isEmpty() || amenityCodes == null) {
            return List.of();
        }
        return amenities.stream()
                .filter(Objects::nonNull)
                .map(code -> code.trim().toUpperCase(Locale.ROOT))
                .filter(amenityCodes::contains)
                .distinct()
                .toList();
    }
}
