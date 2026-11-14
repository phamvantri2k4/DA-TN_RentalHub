package rentalhub_be.ai.nlu;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;
import rentalhub_be.ai.geocoding.GeocodingService;
import rentalhub_be.ai.model.SearchCriteria;

/**
 * Trích xuất tiêu chí có cấu trúc từ câu tiếng Việt bằng luật (deterministic), không dùng LLM.
 *
 * <p>Xử lý: giá (dưới/trên/khoảng, "3 triệu", "2-3tr"), diện tích ("25m2"), bán kính ("trong
 * 2km"), tiện ích (đồng nghĩa → mã có thật), sắp xếp, địa điểm (khớp bộ nhớ geocoding) và
 * từ khoá còn lại. KHÔNG tự suy diễn tiêu chí người dùng không nêu.</p>
 */
@Component
public class RuleBasedCriteriaExtractor {

    private static final String AREA_UNIT = "m2|m\\s*vuong|met\\s*vuong|mét\\s*vuong";
    private static final String NUM = "\\d+(?:[.,]\\d+)?";

    private static final Pattern AREA_RANGE = Pattern.compile(
            "(?<![\\w])(" + NUM + ")\\s*(" + AREA_UNIT + ")?\\s*(?:-|den|toi)\\s*("
                    + NUM + ")\\s*(?:" + AREA_UNIT + ")(?![\\w])");
    private static final Pattern AREA_SINGLE = Pattern.compile(
            "(?<![\\w])(" + NUM + ")\\s*(?:" + AREA_UNIT + ")(?![\\w])");

    private static final Pattern RADIUS_KM = Pattern.compile(
            "(?<![\\w])(" + NUM + ")\\s*(?:km|kilo\\s*met|ki\\s*lo\\s*met|cay\\s*so)(?![\\w])");
    private static final Pattern RADIUS_M = Pattern.compile(
            "(?<![\\w])(?:trong vong|ban kinh|pham vi|cach|gan)\\s+(" + NUM + ")\\s*m(?![\\w])");

    /**
     * "gần ... nhất" với địa điểm chen giữa ("gần Đại học Quy Nhơn nhất") — cụm "gần nhất"
     * không liền nhau nên không khớp phrase cố định. Ưu tiên khoảng cách nhưng KHÔNG lọc cứng.
     */
    private static final Pattern NEAREST_DISTANCE = Pattern.compile(
            "(?<![\\w])gan(?:\\s+\\w+){0,5}\\s+nhat(?![\\w])");
    private static final Pattern GENERIC_LOCATION_QUESTION = Pattern.compile(
            "^(?:khu|khu vuc)\\s+(?:nao|dau|gi|sao)(?:\\s|$).*");

    /** Dung sai quanh giá trị diện tích "khoảng X" (±15%): tránh biến xấp xỉ thành ngưỡng cứng. */
    private static final BigDecimal AREA_APPROX_RATIO = new BigDecimal("0.15");
    private static final List<String> SOFT_BUDGET_PREFERENCES = List.of(
            "gia re", "re tien", "binh dan", "sinh vien", "hoc sinh", "tiet kiem", "vua tui tien",
            "cao cap", "sang trong", "vip");
    private static final Set<String> NON_LOCATION_QUESTIONS = Set.of(
            "nao", "dau", "gi", "sao", "vay", "o dau", "cho nao", "khu", "khu vuc",
            "khu nao", "khu vuc nao", "dia diem nao", "vi tri nao");
    private static final Set<String> QUESTION_PARTICLES = Set.of("nao", "dau", "gi", "sao", "vay");

    /** Viết tắt địa danh phổ biến → tên đầy đủ đã chuẩn hoá không dấu. */
    private static final Map<String, String> LOCATION_ALIASES = Map.ofEntries(
            Map.entry("hcm", "ho chi minh"),
            Map.entry("tphcm", "ho chi minh"),
            Map.entry("sai gon", "ho chi minh"),
            Map.entry("sg", "ho chi minh"),
            Map.entry("hn", "ha noi"),
            Map.entry("dn", "da nang"),
            Map.entry("hp", "hai phong"),
            Map.entry("ct", "can tho"),
            Map.entry("qn", "quy nhon"));

    /**
     * Từ chỉ đơn vị hành chính/không gian chung. Một cụm địa điểm chỉ gồm các từ này
     * ("thành phố", "quận", "khu vực") không đủ để xác định nơi chốn — không được biến
     * thành bộ lọc địa chỉ, cũng không được giữ lại làm từ khoá.
     */
    private static final Set<String> GENERIC_LOCATION_TOKENS = Set.of(
            "thanh", "pho", "tp", "tinh", "quan", "huyen", "xa", "phuong", "duong",
            "mien", "vung", "khu", "vuc", "dia", "diem", "vi", "tri", "gan", "day");

    /**
     * Từ bắt đầu không thể là địa điểm: so sánh giá, đơn vị tiền, từ hỏi. Nếu cụm sau giới từ
     * bắt đầu bằng các từ này thì đó không phải địa điểm — bỏ qua mà KHÔNG xoá khỏi câu, để
     * bước phân tích giá vẫn đọc đúng "dưới/trên … triệu".
     */
    private static final Set<String> NON_LOCATION_START_TOKENS = Set.of(
            "duoi", "tren", "tu", "den", "khoang", "tam", "khong", "qua", "hon", "it",
            "nhat", "toi", "thieu", "cao", "thap", "re", "gia", "trieu", "tr", "nghin",
            "ngan", "dong", "vnd", "nao", "dau", "gi", "sao", "vay");

    private final GeocodingService geocodingService;

    public RuleBasedCriteriaExtractor(GeocodingService geocodingService) {
        this.geocodingService = geocodingService;
    }

    /** Trích xuất từ câu mới, có ghép ngữ cảnh tiêu chí của lượt trước nếu có. */
    public SearchCriteria extract(String rawQuery, SearchCriteria prior) {
        SearchCriteria criteria = SearchCriteria.copyOf(prior);
        clearConversationalCriteria(criteria);
        if (rawQuery == null || rawQuery.isBlank()) {
            return criteria;
        }

        String remaining = VietnameseTextNormalizer.normalizeForExtraction(rawQuery);

        remaining = applyFollowUpCorrections(remaining, criteria);
        remaining = applySort(remaining, criteria);
        remaining = applyNearestPriority(remaining, criteria);
        remaining = applyRadius(remaining, criteria);
        remaining = applyArea(remaining, criteria);
        remaining = applyAmenities(remaining, criteria);
        remaining = applySoftPricePreference(remaining, criteria);
        remaining = applyPrice(remaining, criteria);
        remaining = applyLocation(remaining, criteria);
        remaining = applyPrice(remaining, criteria);
        applyKeyword(remaining, criteria);

        return criteria;
    }

    private String applySoftPricePreference(String text, SearchCriteria criteria) {
        String remaining = text;
        boolean premium = false;
        boolean found = false;
        for (String phrase : SOFT_BUDGET_PREFERENCES) {
            if (!VietnameseTextNormalizer.containsPhrase(remaining, phrase)
                    && !(phrase.equals("gia re")
                            && VietnameseTextNormalizer.containsPhrase(remaining, "re"))) {
                continue;
            }
            found = true;
            premium |= Set.of("cao cap", "sang trong", "vip").contains(phrase);
            remaining = VietnameseTextNormalizer.containsPhrase(remaining, phrase)
                    ? removePhrase(remaining, phrase) : removePhrase(remaining, "re");
        }
        if (found) {
            // A new qualitative preference replaces a remembered numeric limit; it is not a
            // shorthand for inheriting that old hard filter.
            criteria.minPrice(null);
            criteria.maxPrice(null);
            criteria.sort(premium ? "PRICE_DESC" : "PRICE_ASC");
        }
        return remaining;
    }

    private void clearConversationalCriteria(SearchCriteria criteria) {
        String priorKeyword = VietnameseTextNormalizer.normalize(criteria.keyword());
        if (!priorKeyword.isBlank()
                && VietnameseTextNormalizer.tokens(priorKeyword).stream().allMatch(this::isStopword)) {
            criteria.keyword(null);
        }

        String priorLocation = VietnameseTextNormalizer.normalize(criteria.locationText());
        if (!priorLocation.isBlank() && isNonLocationPhrase(priorLocation)) {
            criteria.locationText(null);
            criteria.coordinates(null, null);
            criteria.locationRequested(false);
        }
    }

    /** Áp dụng rõ các phủ định/sửa tiêu chí để yêu cầu mới không bị điều kiện cũ giữ lại. */
    private String applyFollowUpCorrections(String text, SearchCriteria criteria) {
        String remaining = text;
        for (Map.Entry<String, List<String>> entry : VietnameseConceptDictionary.AMENITY_SYNONYMS.entrySet()) {
            boolean removed = false;
            for (String synonym : entry.getValue().stream()
                    .map(VietnameseTextNormalizer::normalize)
                    .sorted(Comparator.comparingInt(String::length).reversed())
                    .toList()) {
                for (String prefix : List.of("khong can", "khong muon", "khong yeu cau", "khong bat buoc",
                        "khong nhat thiet", "bo", "bo qua")) {
                    String clause = prefix + " " + synonym;
                    if (VietnameseTextNormalizer.containsPhrase(remaining, clause)) {
                        criteria.removeAmenity(entry.getKey());
                        remaining = removePhrase(remaining, clause);
                        remaining = removePhrase(remaining, "nua");
                        removed = true;
                        break;
                    }
                }
                if (removed) break;
            }
        }

        List<String> clearPricePhrases = List.of("khong can gioi han gia", "khong gioi han gia",
                "bo gioi han gia", "khong can gia", "bo gia", "khong can ngan sach",
                "khong gioi han ngan sach", "bo ngan sach");
        if (containsAnyPhrase(remaining, clearPricePhrases)) {
            criteria.minPrice(null);
            criteria.maxPrice(null);
            remaining = removeAnyPhrase(remaining, clearPricePhrases);
            remaining = removePhrase(remaining, "nua");
        }
        List<String> clearAreaPhrases = List.of("khong can gioi han dien tich", "khong gioi han dien tich",
                "bo gioi han dien tich", "khong can dien tich", "bo dien tich",
                "khong can kich thuoc", "khong gioi han kich thuoc", "bo kich thuoc");
        if (containsAnyPhrase(remaining, clearAreaPhrases)) {
            criteria.minArea(null);
            criteria.maxArea(null);
            remaining = removeAnyPhrase(remaining, clearAreaPhrases);
            remaining = removePhrase(remaining, "nua");
        }
        return remaining;
    }

    private boolean containsAnyPhrase(String text, List<String> phrases) {
        return phrases.stream().anyMatch(phrase -> VietnameseTextNormalizer.containsPhrase(text, phrase));
    }

    private String removeAnyPhrase(String text, List<String> phrases) {
        String remaining = text;
        for (String phrase : phrases) remaining = removePhrase(remaining, phrase);
        return remaining;
    }

    /**
     * "càng gần ... càng tốt" / "gần nhất": người dùng ưu tiên khoảng cách gần nhưng KHÔNG nêu
     * bán kính cụ thể. Chỉ đặt sắp xếp theo khoảng cách gần nhất, KHÔNG tạo bộ lọc bán kính.
     */
    private String applyNearestPriority(String text, SearchCriteria criteria) {
        for (String phrase : VietnameseConceptDictionary.NEAREST_PRIORITY_PHRASES) {
            if (VietnameseTextNormalizer.containsPhrase(text, phrase)) {
                criteria.sort("NEAREST");
                // KHÔNG xoá cụm từ ở đây: giữ nguyên "gần <địa điểm>" để bước trích địa điểm
                // vẫn nhận ra địa điểm tham chiếu. Token thừa ("càng", "tốt") là stopword.
                return text;
            }
        }
        // "gần <địa điểm> nhất": địa điểm nằm giữa "gần" và "nhất" nên không khớp cụm cố định.
        if (NEAREST_DISTANCE.matcher(text).find()) {
            criteria.sort("NEAREST");
        }
        return text;
    }

    private String applySort(String text, SearchCriteria criteria) {
        for (Map.Entry<String, String> entry : VietnameseConceptDictionary.SORT_KEYWORDS.entrySet()) {
            if (VietnameseTextNormalizer.containsPhrase(text, entry.getKey())) {
                criteria.sort(entry.getValue());
                return removePhrase(text, entry.getKey());
            }
        }
        return text;
    }

    private String applyRadius(String text, SearchCriteria criteria) {
        Matcher meters = RADIUS_M.matcher(text);
        if (meters.find()) {
            BigDecimal value = parseNumber(meters.group(1));
            if (value != null) {
                criteria.radiusKm(value.divide(BigDecimal.valueOf(1000), 3, RoundingMode.HALF_UP)
                        .doubleValue());
            }
            return removeSpan(text, meters.start(), meters.end());
        }

        Matcher km = RADIUS_KM.matcher(text);
        if (km.find()) {
            BigDecimal value = parseNumber(km.group(1));
            if (value != null) {
                criteria.radiusKm(value.doubleValue());
            }
            return removeSpan(text, km.start(), km.end());
        }
        return text;
    }

    private String applyArea(String text, SearchCriteria criteria) {
        Matcher range = AREA_RANGE.matcher(text);
        if (range.find()) {
            BigDecimal first = parseNumber(range.group(1));
            BigDecimal second = parseNumber(range.group(3));
            if (first != null && second != null) {
                criteria.minArea(null);
                criteria.maxArea(null);
                criteria.minArea(first);
                criteria.maxArea(second);
            }
            return removeSpan(text, range.start(), range.end());
        }

        Matcher single = AREA_SINGLE.matcher(text);
        if (single.find()) {
            BigDecimal value = parseNumber(single.group(1));
            if (value != null) {
                String prefix = text.substring(0, single.start());
                if (endsWithComparator(prefix, "duoi", "it hon", "nho hon", "khong qua", "toi da")) {
                    criteria.minArea(null);
                    criteria.maxArea(value);
                } else if (endsWithComparator(prefix, "tren", "hon", "lon hon", "it nhat", "toi thieu")) {
                    criteria.maxArea(null);
                    criteria.minArea(value);
                } else {
                    // Diện tích nêu đơn lẻ ("khoảng 20m2", "phòng 25m2") là XẤP XỈ, không phải
                    // ngưỡng cứng. Dùng dải ±15% quanh giá trị để không loại oan phòng gần đúng.
                    BigDecimal tolerance = value.multiply(AREA_APPROX_RATIO)
                            .setScale(1, RoundingMode.HALF_UP);
                    criteria.minArea(null);
                    criteria.maxArea(null);
                    criteria.minArea(value.subtract(tolerance).max(BigDecimal.ZERO)
                            .setScale(1, RoundingMode.HALF_UP));
                    criteria.maxArea(value.add(tolerance).setScale(1, RoundingMode.HALF_UP));
                }
            }
            return removeSpan(text, single.start(), single.end());
        }
        return text;
    }

    private boolean endsWithComparator(String prefix, String... words) {
        String trimmed = prefix.trim();
        for (String word : words) {
            if (trimmed.endsWith(word)) {
                return true;
            }
        }
        return false;
    }

    private String applyAmenities(String text, SearchCriteria criteria) {
        List<Map.Entry<String, List<String>>> entries =
                new ArrayList<>(VietnameseConceptDictionary.AMENITY_SYNONYMS.entrySet());
        // Cụm dài trước để "gac lung" không bị "gac" cắt mất.
        entries.sort(Comparator.comparingInt(
                (Map.Entry<String, List<String>> entry) -> longestSynonym(entry.getValue())).reversed());

        String remaining = text;
        for (Map.Entry<String, List<String>> entry : entries) {
            List<String> synonyms = new ArrayList<>(entry.getValue());
            synonyms.sort(Comparator.comparingInt(String::length).reversed());
            for (String synonym : synonyms) {
                if (VietnameseTextNormalizer.containsPhrase(remaining, synonym)) {
                    criteria.addAmenity(entry.getKey());
                    remaining = removePhrase(remaining, synonym);
                    break;
                }
            }
        }
        return remaining;
    }

    private int longestSynonym(List<String> synonyms) {
        int max = 0;
        for (String synonym : synonyms) {
            max = Math.max(max, synonym.length());
        }
        return max;
    }

    private String applyLocation(String text, SearchCriteria criteria) {
        // Try each preposition occurrence; keep the longest non-generic location phrase found.
        String bestPhrase = "";
        int bestIndex = -1;
        // Collect generic-only phrases (e.g. "thành phố" standalone) that should be stripped
        // from remaining text so they don't pollute keywords. Use strings, not spans, to avoid
        // offset errors after repeated removals.
        List<String> genericPhrases = new ArrayList<>();
        for (String preposition : VietnameseConceptDictionary.LOCATION_PREPOSITIONS) {
            int index = indexOfPhrase(text, preposition);
            if (index < 0) continue;
            int end = index + VietnameseTextNormalizer.normalize(preposition).length();
            String phrase = takeLocationPhrase(text.substring(end).trim());
            if (!phrase.isBlank() && !isNonLocationPhrase(phrase)) {
                if (phrase.length() > bestPhrase.length()) {
                    bestPhrase = phrase;
                    bestIndex = index;
                }
            } else if (!phrase.isBlank() && isNonLocationPhrase(phrase)) {
                genericPhrases.add(phrase);
            }
            // When takeLocationPhrase returns "" because the admin prefix was the entire
            // remainder (e.g. "ở thành phố"), record that prefix for removal too.
            if (phrase.isBlank()) {
                String after = text.substring(end).trim();
                Matcher m = Pattern.compile("^(thanh\\s+pho|tp|tinh|quan|huyen|phuong|xa)(?![\\w])")
                        .matcher(after);
                if (m.find()) {
                    genericPhrases.add(m.group());
                }
            }
        }

        Optional<String> known = geocodingService.detectKnownPlace(text);
        if (known.isPresent()) {
            criteria.locationText(known.get());
            criteria.locationRequested(true);
            String remainder = removeTokens(text, known.get());
            remainder = removePhrase(remainder, "thanh pho");
            remainder = removePhrase(remainder, "tp");
            return remainder;
        }
        // Street names ("đường Vũ Bảo") are often not in the geocoding seed list. Still
        // extract the location clause deterministically so AI search can match the stored
        // address "22 Vũ Bảo" instead of treating the entire inventory as relevant.
        if (bestIndex < 0) {
            Matcher street = Pattern.compile(
                    "(?<![\\w])(?:(?:o|tai|gan|quanh)\\s+)?(?:duong|pho|hem|ngo)\\s+(.+)$")
                    .matcher(text);
            if (street.find()) {
                String phrase = takeLocationPhrase(street.group(1));
                if (!phrase.isBlank() && !isNonLocationPhrase(phrase)) {
                    Matcher typeMatcher = Pattern.compile("(?:duong|pho|hem|ngo)")
                            .matcher(text.substring(street.start(), street.end()));
                    String streetType = typeMatcher.find() ? typeMatcher.group() : "duong";
                    criteria.locationText(streetType + " " + phrase);
                    criteria.locationRequested(true);
                    return removePhrase(text, streetType + " " + phrase);
                }
            }
        }
        if (bestIndex >= 0) {
            String canonical = VietnameseTextNormalizer.normalize(bestPhrase);
            canonical = canonical.replaceFirst("^(ho chi minh|ho chi minh city|tp ho chi minh)$", "ho chi minh");
            criteria.locationText(canonical);
            criteria.locationRequested(true);
            return removeTokens(removePhrase(text, "thanh pho"), bestPhrase);
        }
        // No real location found — strip bare generic admin words so they don't become keywords.
        String cleaned = text;
        for (String gp : genericPhrases) {
            cleaned = removePhrase(cleaned, gp);
        }
        return cleaned;
    }

    private boolean isNonLocationPhrase(String phrase) {
        String normalized = VietnameseTextNormalizer.normalize(phrase);
        if (normalized.isBlank() || NON_LOCATION_QUESTIONS.contains(normalized)) {
            return true;
        }
        List<String> tokens = VietnameseTextNormalizer.tokens(normalized);
        // A phrase consisting entirely of generic administrative words (e.g. "thành phố",
        // "quận", "phường") is not an identifiable location. An empty token list after
        // normalization also counts as generic.
        return tokens.isEmpty() || tokens.stream().allMatch(GENERIC_LOCATION_TOKENS::contains);
    }

    /**
     * Vị trí xuất hiện của cụm trên BIÊN TỪ. Dùng {@code String.indexOf} thô sẽ khớp nhầm
     * giới từ ngắn nằm trong từ khác — ví dụ "o" (ở) nằm trong "phong" khiến địa điểm bị cắt
     * thành mẩu rác ("ng"). Trả -1 nếu không có.
     */
    private int indexOfPhrase(String text, String phrase) {
        String needle = VietnameseTextNormalizer.normalize(phrase);
        if (needle.isEmpty() || text == null) {
            return -1;
        }
        Matcher matcher = Pattern.compile(
                "(?<![\\w])" + Pattern.quote(needle) + "(?![\\w])").matcher(text);
        return matcher.find() ? matcher.start() : -1;
    }

    /** Lấy tối đa 4 token đầu tiên làm cụm địa điểm, dừng ở số/stopword. */
    private String takeLocationPhrase(String after) {
        String locationText = VietnameseTextNormalizer.normalizeForExtraction(after);
        if (GENERIC_LOCATION_QUESTION.matcher(locationText).matches()) return "";
        // Strip leading administrative prefixes ("thành phố", "tỉnh", …) that do not
        // identify a place on their own. The regex allows them at the start with trailing space,
        // OR the entire string being just one of these tokens (no trailing content needed).
        locationText = locationText.replaceFirst(
                "^(?:thanh\\s+pho|tp|tinh|quan|huyen|phuong|xa|khu\\s+vuc|duong|pho|hem|ngo)(?:\\s+|$)", "").trim();
        List<String> tokens = VietnameseTextNormalizer.tokens(locationText);
        if (tokens.isEmpty()) {
            return "";
        }
        if (NON_LOCATION_START_TOKENS.contains(tokens.get(0))) {
            return "";
        }
        // Viết tắt địa danh ("hcm", "hn", "qn"...) quá ngắn để so khớp toạ độ nhưng vẫn hợp lệ —
        // chuẩn hoá sang tên đầy đủ trước khi kiểm tra từ không phải địa điểm.
        String alias = LOCATION_ALIASES.get(locationText.replace(" ", ""));
        if (alias != null) {
            locationText = alias;
            tokens = VietnameseTextNormalizer.tokens(locationText);
        }
        List<String> phrase = new ArrayList<>();
        for (String token : tokens) {
            if (phrase.size() >= 4 || token.matches("\\d+")) {
                break;
            }
            if (QUESTION_PARTICLES.contains(token)) {
                break;
            }
            if (Set.of("va", "voi", "duoi", "tren", "gia", "tim", "kiem", "can", "muon", "gan",
                    "khoang", "cang", "tot", "nua", "nhat", "khong", "qua").contains(token)) {
                break;
            }
            phrase.add(token);
        }
        return String.join(" ", phrase);
    }

    private String applyPrice(String text, SearchCriteria criteria) {
        String remaining = VietnamesePriceParser.normalizeGroupedAmounts(text);

        Optional<VietnamesePriceParser.PriceClause> parsed = VietnamesePriceParser.parse(remaining);
        if (parsed.isEmpty()) {
            return remaining;
        }
        VietnamesePriceParser.PriceClause clause = parsed.get();
        if (clause.kind() == VietnamesePriceParser.Kind.RANGE) {
            criteria.minPrice(null);
            criteria.maxPrice(null);
        } else if (clause.min() != null) {
            criteria.maxPrice(null);
        } else if (clause.max() != null) {
            criteria.minPrice(null);
        }
        if (clause.min() != null) {
            criteria.minPrice(clause.min());
        }
        if (clause.max() != null) {
            criteria.maxPrice(clause.max());
        }
        return removeSpan(remaining, clause.start(), clause.end());
    }

    private void applyKeyword(String remaining, SearchCriteria criteria) {
        List<String> tokens = VietnameseTextNormalizer.tokens(remaining);
        List<String> keywordTokens = new ArrayList<>();
        Set<String> searchIntentWords = Set.of(
                "tim", "kiem", "tro", "phong", "thue", "can", "muon", "cho", "toi", "minh",
                "o", "tai", "khu", "vuc", "gan", "co", "gia", "re", "nha", "nguyen",
                "q1", "q3", "q5", "q7", "q10");
        for (String token : tokens) {
            if (token.length() < 2 || token.matches("\\d+") || isStopword(token)
                    || searchIntentWords.contains(token)) {
                continue;
            }
            keywordTokens.add(token);
        }
        if (!keywordTokens.isEmpty()) {
            criteria.keyword(String.join(" ", keywordTokens));
        }
    }

    private boolean isStopword(String token) {
        for (String stopword : VietnameseConceptDictionary.STOPWORDS) {
            if (stopword.equals(token)) {
                return true;
            }
        }
        return false;
    }

    private BigDecimal parseNumber(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return new BigDecimal(raw.replace(',', '.').trim());
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private String removePhrase(String text, String phrase) {
        String needle = Pattern.quote(VietnameseTextNormalizer.normalize(phrase));
        String regex = "(?<![\\w])" + needle + "(?![\\w])";
        return text.replaceFirst(regex, " ").replaceAll("\\s+", " ").trim();
    }

    private static String removeNormalizedPhrase(String text, String phrase) {
        String needle = Pattern.quote(VietnameseTextNormalizer.normalize(phrase));
        return text.replaceFirst("(?<![\\w])" + needle + "(?![\\w])", " ")
                .replaceAll("\\s+", " ").trim();
    }

    private String removeTokens(String text, String phrase) {
        String remaining = text;
        for (String token : VietnameseTextNormalizer.tokens(phrase)) {
            remaining = removePhrase(remaining, token);
        }
        return remaining;
    }

    private String removeSpan(String text, int start, int end) {
        return (text.substring(0, start) + " " + text.substring(end))
                .replaceAll("\\s+", " ").trim();
    }
}
