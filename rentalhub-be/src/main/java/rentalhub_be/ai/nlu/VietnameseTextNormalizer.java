package rentalhub_be.ai.nlu;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Chuẩn hoá văn bản tiếng Việt cho AI Search: chữ thường, bỏ dấu, đ→d, gộp khoảng trắng,
 * tách từ. Nhờ bỏ dấu nên "đại học" và "dai hoc" cho cùng khoá tra cứu.
 */
public final class VietnameseTextNormalizer {

    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");
    private static final Pattern NON_ALNUM = Pattern.compile("[^a-z0-9\\s]");
    private static final Pattern NON_ALNUM_EXTRACT = Pattern.compile("[^a-z0-9\\s.,-]");
    private static final Pattern MULTISPACE = Pattern.compile("\\s+");

    private VietnameseTextNormalizer() {
    }

    /** Chữ thường, bỏ dấu, bỏ ký tự đặc biệt, gộp khoảng trắng; giữ khoảng trắng giữa từ. */
    public static String normalize(String input) {
        if (input == null) {
            return "";
        }
        String decomposed = Normalizer.normalize(input, Normalizer.Form.NFD);
        String withoutDiacritics = DIACRITICS.matcher(decomposed).replaceAll("");
        String lowered = withoutDiacritics.toLowerCase(Locale.ROOT).replace('đ', 'd');
        String cleaned = NON_ALNUM.matcher(lowered).replaceAll(" ");
        return MULTISPACE.matcher(cleaned).replaceAll(" ").trim();
    }

    /**
     * Như {@link #normalize(String)} nhưng GIỮ các ký tự số học {@code . , -} để còn phân tích
     * được khoảng giá/diện tích ("2-3 triệu", "1.5-2 tr", "20-25m2"). Dùng riêng cho bước trích
     * xuất tiêu chí, không dùng cho embedding/từ khoá.
     */
    public static String normalizeForExtraction(String input) {
        if (input == null) {
            return "";
        }
        String decomposed = Normalizer.normalize(input, Normalizer.Form.NFD);
        String withoutDiacritics = DIACRITICS.matcher(decomposed).replaceAll("");
        String lowered = withoutDiacritics.toLowerCase(Locale.ROOT).replace('đ', 'd');
        String cleaned = NON_ALNUM_EXTRACT.matcher(lowered).replaceAll(" ");
        return MULTISPACE.matcher(cleaned).replaceAll(" ").trim();
    }

    /** Khoá tra cứu: như normalize nhưng bỏ hết khoảng trắng để so khớp linh hoạt. */
    public static String normalizeKey(String input) {
        return normalize(input).replace(" ", "");
    }

    /** Tách thành danh sách token (đã chuẩn hoá, bỏ rỗng). */
    public static List<String> tokens(String input) {
        String normalized = normalize(input);
        if (normalized.isEmpty()) {
            return List.of();
        }
        List<String> tokens = new ArrayList<>();
        for (String token : normalized.split(" ")) {
            if (!token.isEmpty()) {
                tokens.add(token);
            }
        }
        return tokens;
    }

    /** Chuỗi đã chuẩn hoá còn chứa cụm khoá dạng "phrase" hay không (so khớp trên biên từ). */
    public static boolean containsPhrase(String normalizedText, String phrase) {
        if (normalizedText == null || phrase == null || phrase.isBlank()) {
            return false;
        }
        String needle = normalize(phrase);
        if (needle.isEmpty()) {
            return false;
        }
        // Chuẩn hoá lại haystack để dấu câu (, . ; -) cũng được coi là biên từ — văn bản trích
        // xuất giữ dấu câu ("máy lạnh, nhà vệ sinh") nên nếu không sẽ bỏ sót cụm.
        String haystack = " " + normalize(normalizedText) + " ";
        return haystack.contains(" " + needle + " ");
    }
}
