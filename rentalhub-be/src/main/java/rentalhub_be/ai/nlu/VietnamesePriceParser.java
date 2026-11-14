package rentalhub_be.ai.nlu;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Bộ phân tích số tiền tiếng Việt (deterministic, không dùng LLM).
 *
 * <p>Nhận câu đã được {@link VietnameseTextNormalizer#normalizeForExtraction(String)} (bỏ dấu,
 * chữ thường) và trích ra MỘT mệnh đề giá gồm giá trị tối thiểu và/hoặc tối đa, kèm khoảng ký tự
 * đã tiêu thụ để bên gọi có thể cắt khỏi câu trước khi tạo từ khoá.</p>
 *
 * <p>Điểm mấu chốt so với regex đơn giản trước đây: một số tiền là một ĐƠN VỊ CÓ CẤU TRÚC
 * {@code <số> [<đơn vị>] [<phần lẻ>]}, trong đó phần lẻ có thể là chữ số thứ mười ("1 triệu 9" =
 * 1,9 triệu) hoặc "rưỡi" ("2 triệu rưỡi" = 2,5 triệu). Vì vậy "dưới 1 triệu 9" được đọc trọn vẹn
 * thành 1.900.000đ thay vì bị cắt còn 1.000.000đ.</p>
 *
 * <p>Hỗ trợ: triệu/tr/million, nghìn/ngàn/k, trăm nghìn/trăm ngàn, VND/đồng, số thập phân
 * ("1.5", "2,5"), số rút gọn ("3tr5"), và các từ so sánh: dưới/trên/tối đa/tối thiểu/ít nhất/
 * không quá/khoảng/tầm/từ…đến…/hơn.</p>
 */
public final class VietnamesePriceParser {

    /** Loại mệnh đề giá đã nhận diện. */
    public enum Kind {
        /** Khoảng giá hai đầu ("từ 2 đến 3 triệu", "2-3tr"). */
        RANGE,
        /** Giới hạn trên ("dưới", "không quá", "tối đa"). */
        MAX,
        /** Giới hạn dưới ("trên", "ít nhất", "tối thiểu"). */
        MIN,
        /** Xấp xỉ ngân sách ("khoảng", "tầm", "giá"). */
        APPROX,
        /** Số tiền trần không kèm từ so sánh ("2 triệu" → ngân sách tối đa). */
        BARE
    }

    /** Mệnh đề giá: giới hạn dưới/tối đa (có thể null một đầu) và khoảng ký tự đã khớp. */
    public record PriceClause(BigDecimal min, BigDecimal max, Kind kind, int start, int end) {

        public boolean hasAny() {
            return min != null || max != null;
        }
    }

    private static final BigDecimal HUNDRED_THOUSAND = BigDecimal.valueOf(100_000);
    private static final BigDecimal ONE_MILLION = BigDecimal.valueOf(1_000_000);
    private static final BigDecimal ONE_THOUSAND = BigDecimal.valueOf(1_000);
    private static final BigDecimal HALF = new BigDecimal("0.5");

    private static final String UNIT =
            "tram\\s+nghin|tram\\s+ngan|trieu|tr|million|nghin|ngan|vnd|dong|k";

    private static final String MAX_WORDS =
            "duoi|it hon|nho hon|khong qua|ko qua|k qua|toi da|re hon|be hon|thap hon|"
                    + "khong cao hon|khong hon|<=|<";
    private static final String MIN_WORDS =
            "tren|lon hon|it nhat|toi thieu|cao hon|dat hon|nhieu hon|>=|>";
    private static final String APPROX_WORDS = "khoang\\s+chung|khoang|tam|chung|gia";

    private static final Pattern RANGE = Pattern.compile(
            "(?<![\\w])(?:tu\\s+)?"
                    + amount("1") + "\\s*(?:-|den|toi)\\s*" + amount("2")
                    + "(?![\\w])");
    private static final Pattern MAX = Pattern.compile(
            "(?<![\\w])(?:" + MAX_WORDS + ")\\s*" + amount("1") + "(?![\\w])");
    private static final Pattern MIN = Pattern.compile(
            "(?<![\\w])(?:" + MIN_WORDS
                    + "|(?<!nho\\s)(?<!it\\s)(?<!re\\s)(?<!be\\s)(?<!thap\\s)hon)\\s*"
                    + amount("1") + "(?![\\w])");
    private static final Pattern APPROX = Pattern.compile(
            "(?<![\\w])(?:" + APPROX_WORDS + ")\\s*" + amount("1") + "(?![\\w])");
    private static final Pattern BARE = Pattern.compile(
            "(?<![\\w])" + amount("1") + "(?![\\w])");

    private static final Pattern GROUPED = Pattern.compile(
            "(?<![\\d])(\\d{1,3}(?:[.,]\\d{3})+)(?!\\d)");

    private VietnamesePriceParser() {
    }

    /**
     * Một mệnh đề số tiền: {@code <num>} + đơn vị tùy chọn + phần lẻ tùy chọn. Tên nhóm được hậu
     * tố để ghép hai vế trong khoảng giá mà không trùng tên nhóm.
     */
    private static String amount(String suffix) {
        return "(?<num" + suffix + ">\\d+(?:[.,]\\d+)?)\\s*(?<unit" + suffix + ">" + UNIT + ")?"
                + "(?:(?:\\s*(?<sub" + suffix + ">[1-9])(?![\\d\\w]))"
                + "|(?:\\s+(?<ruoi" + suffix + ">ruoi)(?![\\w])))?";
    }

    /**
     * Chuẩn hoá số tiền có phân cách nghìn ("3.000.000", "1,500,000") về chuỗi chữ số liền
     * ("3000000") để bộ phân tích nhận đúng. Chỉ áp dụng cho số có từ 6 chữ số trở lên, tránh
     * nhầm với số thập phân ("2,5", "1.5").
     */
    public static String normalizeGroupedAmounts(String text) {
        if (text == null || text.isBlank()) {
            return text;
        }
        Matcher matcher = GROUPED.matcher(text);
        StringBuilder builder = new StringBuilder();
        int last = 0;
        while (matcher.find()) {
            String plain = matcher.group(1).replace(".", "").replace(",", "");
            if (plain.length() < 6) {
                continue;
            }
            builder.append(text, last, matcher.start()).append(plain);
            last = matcher.end();
        }
        builder.append(text.substring(last));
        return builder.toString();
    }

    /** Trích mệnh đề giá đầu tiên trong câu (đã chuẩn hoá bỏ dấu) nếu có. */
    public static Optional<PriceClause> parse(String text) {
        if (text == null || text.isBlank()) {
            return Optional.empty();
        }
        Optional<PriceClause> range = parseRange(text);
        if (range.isPresent()) {
            return range;
        }
        // Bare "re hon" is a qualitative soft preference, not a valid price comparator unless
        // it is followed by an explicit numeric amount (which is matched by MAX above).
        if (Pattern.compile("(?<![\\w])re\\s+hon(?!\\s*\\d)").matcher(text).find()) {
            String withoutSoftComparative = text.replaceFirst(
                    "(?<![\\w])re\\s+hon(?!\\s*\\d)", " ");
            return parse(withoutSoftComparative);
        }
        Optional<PriceClause> max = firstNonNull(MAX, text, Kind.MAX);
        if (max.isPresent()) {
            return max;
        }
        Optional<PriceClause> min = firstNonNull(MIN, text, Kind.MIN);
        if (min.isPresent()) {
            return min;
        }
        Optional<PriceClause> approx = firstNonNull(APPROX, text, Kind.APPROX);
        if (approx.isPresent()) {
            return approx;
        }
        return firstNonNull(BARE, text, Kind.BARE);
    }

    private static Optional<PriceClause> parseRange(String text) {
        Matcher matcher = RANGE.matcher(text);
        if (!matcher.find()) {
            return Optional.empty();
        }
        BigDecimal firstUnit = multiplier(matcher.group("unit1"));
        BigDecimal secondUnit = multiplier(matcher.group("unit2"));
        // Đơn vị có thể chỉ xuất hiện ở một đầu ("2-3 triệu", "1.5-2 tr"); đầu còn lại dùng chung.
        BigDecimal shared = firstUnit != null ? firstUnit : secondUnit;
        BigDecimal first = amountValue(matcher, "1", shared);
        BigDecimal second = amountValue(matcher, "2", shared);
        if (first == null || second == null) {
            return Optional.empty();
        }
        BigDecimal min = first.min(second);
        BigDecimal max = first.max(second);
        return Optional.of(new PriceClause(min, max, Kind.RANGE, matcher.start(), matcher.end()));
    }

    private static Optional<PriceClause> firstNonNull(Pattern pattern, String text, Kind kind) {
        Matcher matcher = pattern.matcher(text);
        while (matcher.find()) {
            BigDecimal value = amountValue(matcher, "1", null);
            if (value == null) {
                continue;
            }
            BigDecimal min = kind == Kind.MIN ? value : null;
            BigDecimal max = kind == Kind.MIN ? null : value;
            return Optional.of(new PriceClause(min, max, kind, matcher.start(), matcher.end()));
        }
        return Optional.empty();
    }

    /**
     * Tính giá trị một vế số tiền. {@code sharedMultiplier} là đơn vị dùng chung khi bên này không
     * ghi đơn vị (chỉ trong khoảng giá). Không có đơn vị thì chỉ nhận số đủ lớn (≥ 100.000) coi như
     * VND, để không biến "3-4 người" hay "25" thành tiền.
     */
    private static BigDecimal amountValue(Matcher matcher, String suffix, BigDecimal sharedMultiplier) {
        BigDecimal number = parseNumber(matcher.group("num" + suffix));
        if (number == null) {
            return null;
        }
        BigDecimal unitMultiplier = multiplier(matcher.group("unit" + suffix));
        BigDecimal effective = unitMultiplier != null ? unitMultiplier : sharedMultiplier;
        if (effective == null) {
            if (number.compareTo(HUNDRED_THOUSAND) < 0) {
                return null;
            }
            effective = BigDecimal.ONE;
        }

        BigDecimal total = number.multiply(effective);
        if (effective.compareTo(BigDecimal.ONE) > 0) {
            String ruoi = matcher.group("ruoi" + suffix);
            String sub = matcher.group("sub" + suffix);
            if (ruoi != null) {
                total = total.add(effective.multiply(HALF));
            } else if (sub != null) {
                // Chữ số thứ mười của đơn vị: "1 triệu 9" → 1.000.000 + 900.000.
                total = total.add(effective.multiply(new BigDecimal(sub)).divide(BigDecimal.TEN));
            }
        }
        return total.setScale(0, RoundingMode.HALF_UP);
    }

    private static BigDecimal multiplier(String unit) {
        if (unit == null) {
            return null;
        }
        String normalized = unit.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
        return switch (normalized) {
            case "trieu", "tr", "million" -> ONE_MILLION;
            case "nghin", "ngan", "k" -> ONE_THOUSAND;
            case "tram nghin", "tram ngan" -> HUNDRED_THOUSAND;
            case "vnd", "dong" -> BigDecimal.ONE;
            default -> null;
        };
    }

    private static BigDecimal parseNumber(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return new BigDecimal(raw.replace(',', '.').trim());
        } catch (NumberFormatException exception) {
            return null;
        }
    }
}
