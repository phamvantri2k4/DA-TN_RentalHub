package rentalhub_be.ai.review;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** Deterministic Vietnamese aspect/sentiment analyzer. Evidence is always a substring of input. */
@Component
public class ReviewAspectAnalyzer {

    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private static final Map<String, List<String>> ASPECT_TERMS = aspects();
    private static final List<String> POSITIVE_TERMS = List.of(
            "tot", "rat tot", "sach", "rong", "thoang", "than thien", "nhiet tinh", "tien loi",
            "an toan", "yen tinh", "re", "dep", "moi", "on dinh", "dung gio", "de chiu");
    private static final List<String> NEGATIVE_TERMS = List.of(
            "kem", "nong", "on ao", "dat", "cao", "ban", "bui", "hu", "hong",
            "khong tot", "khong sach", "bat tien", "khong an toan", "mat dien", "ro ri");
    private static final List<String> NEGATIONS = List.of("khong", "chua", "chang", "khong duoc");
    private static final List<String> CONTRAST = List.of("nhung", "tuy nhien", "song", "con");

    public Analysis analyze(String rawComment) {
        String comment = clean(rawComment);
        if (comment.isBlank() || normalized(comment).length() < 4) {
            return new Analysis(comment, Sentiment.NEUTRAL, List.of());
        }
        String normalized = normalized(comment);
        List<AspectEvidence> evidence = new ArrayList<>();
        for (Map.Entry<String, List<String>> aspect : ASPECT_TERMS.entrySet()) {
            for (String term : aspect.getValue()) {
                int at = findTerm(normalized, term);
                if (at < 0) continue;
                String snippet = evidenceSnippet(comment, normalized, at, term.length());
                Sentiment sentiment = sentimentFor(normalized, at, term.length());
                evidence.add(new AspectEvidence(aspect.getKey(), sentiment, snippet));
                break;
            }
        }
        return new Analysis(comment, overallSentiment(normalized, evidence), List.copyOf(evidence));
    }

    public String clean(String value) {
        if (value == null) return "";
        return value.replaceAll("[\\p{Cc}&&[^\\r\\n\\t]]", "")
                .replaceAll("[\\t\\r\\n]+", " ").replaceAll("\\s+", " ").trim();
    }

    private Sentiment sentimentFor(String text, int index, int termLength) {
        int start = 0;
        int end = text.length();
        for (String marker : CONTRAST) {
            int from = 0;
            while (from < text.length()) {
                int markerAt = text.indexOf(marker, from);
                if (markerAt < 0) break;
                if (markerAt < index) start = Math.max(start, markerAt + marker.length());
                else if (markerAt > index) end = Math.min(end, markerAt);
                from = markerAt + marker.length();
            }
        }
        start = Math.max(start, index - 45);
        end = Math.min(end, index + termLength + 45);
        String context = text.substring(start, end);
        boolean positive = containsAny(context, POSITIVE_TERMS);
        boolean negative = containsAny(context, NEGATIVE_TERMS);
        if (containsAny(text.substring(start, index), NEGATIONS)) {
            boolean swap = positive;
            positive = negative || swap;
            negative = swap || negative;
        }
        if (positive && negative) return Sentiment.MIXED;
        if (negative) return Sentiment.NEGATIVE;
        if (positive) return Sentiment.POSITIVE;
        return Sentiment.NEUTRAL;
    }

    private Sentiment overallSentiment(String text, List<AspectEvidence> evidence) {
        boolean positive = containsAny(text, POSITIVE_TERMS);
        boolean negative = containsAny(text, NEGATIVE_TERMS);
        positive |= hasPositiveClause(text);
        negative |= hasNegativeClause(text);
        if (!evidence.isEmpty()) {
            positive |= evidence.stream().anyMatch(item -> item.sentiment() == Sentiment.POSITIVE);
            negative |= evidence.stream().anyMatch(item -> item.sentiment() == Sentiment.NEGATIVE);
        }
        if (positive && negative) return Sentiment.MIXED;
        if (positive) return Sentiment.POSITIVE;
        if (negative) return Sentiment.NEGATIVE;
        return Sentiment.NEUTRAL;
    }

    private String evidenceSnippet(String original, String normalized, int index, int length) {
        // Normalization strips accents but retains one UTF-16 code unit per source character in Vietnamese.
        int start = Math.max(0, index - 18);
        int end = Math.min(original.length(), index + length + 24);
        return original.substring(start, end).trim();
    }

    private boolean containsAny(String text, List<String> terms) {
        return terms.stream().anyMatch(term -> findTerm(text, term) >= 0);
    }

    private boolean hasPositiveClause(String text) {
        for (String marker : CONTRAST) {
            int at = text.indexOf(marker);
            if (at > 0 && containsAny(text.substring(0, at), POSITIVE_TERMS)) return true;
        }
        return false;
    }

    private boolean hasNegativeClause(String text) {
        for (String marker : CONTRAST) {
            int at = text.indexOf(marker);
            if (at >= 0 && containsAny(text.substring(at + marker.length()), NEGATIVE_TERMS)) return true;
        }
        return false;
    }

    private int findTerm(String text, String term) {
        java.util.regex.Matcher matcher = Pattern.compile("(?<![\\p{L}\\p{N}])"
                + Pattern.quote(term) + "(?![\\p{L}\\p{N}])").matcher(text);
        return matcher.find() ? matcher.start() : -1;
    }

    private String normalized(String text) {
        StringBuilder result = new StringBuilder(text.length());
        text.codePoints().forEach(codePoint -> {
            String character = new String(Character.toChars(codePoint));
            result.append(MARKS.matcher(Normalizer.normalize(character, Normalizer.Form.NFD))
                    .replaceAll("").toLowerCase(Locale.ROOT));
        });
        return result.toString().replace('đ', 'd');
    }

    private static Map<String, List<String>> aspects() {
        Map<String, List<String>> map = new LinkedHashMap<>();
        map.put("Location", List.of("vi tri", "gan", "di lai", "giao thong", "khu vuc", "cho", "truong hoc"));
        map.put("Cleanliness", List.of("sach", "ve sinh", "ban", "bui", "moc"));
        map.put("Room Quality", List.of("chat luong", "phong dep", "phong moi", "hu hong", "xuong cap", "am moc"));
        map.put("Space", List.of("rong", "chat", "dien tich", "thoang", "bi", "ngot ngat"));
        map.put("Amenities", List.of("tien ich", "may lanh", "dieu hoa", "noi that", "giuong", "tu do", "wifi", "thang may"));
        map.put("Price", List.of("gia", "tien thue", "dat", "re", "chi phi"));
        map.put("Landlord", List.of("chu tro than thien", "chu tro nhiet tinh", "chu tro", "chu nha",
                "chu than thien", "nhiet tinh", "ho tro", "chu de"));
        map.put("Security", List.of("an ninh", "an toan", "bao ve", "khoa cua", "mat trom"));
        map.put("Noise", List.of("on ao", "tieng on", "cach am", "yen tinh", "on"));
        map.put("Utilities", List.of("tien dien", "tien nuoc", "tien dien hoi cao", "tien nuoc hoi cao",
                "dien", "nuoc", "rac", "internet", "mang"));
        return Map.copyOf(map);
    }

    public enum Sentiment { POSITIVE, NEUTRAL, NEGATIVE, MIXED }

    public record AspectEvidence(String aspect, Sentiment sentiment, String evidence) { }

    public record Analysis(String comment, Sentiment sentiment, List<AspectEvidence> aspects) { }
}
