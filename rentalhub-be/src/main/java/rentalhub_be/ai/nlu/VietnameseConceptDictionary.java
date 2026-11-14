package rentalhub_be.ai.nlu;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Từ điển khái niệm tiếng Việt (không dấu) cho AI Search: đồng nghĩa tiện ích, cách nói
 * giá/diện tích/khoảng cách và các từ nối. Chỉ ánh xạ tới đúng 5 mã tiện ích có thật trong DB.
 */
public final class VietnameseConceptDictionary {

    /** Tiện ích → các cụm đồng nghĩa (đã chuẩn hoá không dấu). */
    public static final Map<String, List<String>> AMENITY_SYNONYMS = buildAmenitySynonyms();

    /** Cụm từ nối vị trí: phần theo sau thường là địa điểm. */
    public static final List<String> LOCATION_PREPOSITIONS = List.of(
            "gan", "gần", "cach", "cách", "quanh", "khu vuc", "khu vực", "tai", "tại",
            "o", "ở", "xung quanh", "near", "around");

    /** Từ khoá sắp xếp (đã chuẩn hoá). */
    public static final Map<String, String> SORT_KEYWORDS = Map.ofEntries(
            Map.entry("gia thap nhat", "PRICE_ASC"),
            Map.entry("gia re nhat", "PRICE_ASC"),
            Map.entry("re hon", "PRICE_ASC"),
            Map.entry("gia mem hon", "PRICE_ASC"),
            Map.entry("binh dan hon", "PRICE_ASC"),
            Map.entry("gia thap den cao", "PRICE_ASC"),
            Map.entry("thap den cao", "PRICE_ASC"),
            Map.entry("re nhat", "PRICE_ASC"),
            Map.entry("gia cao nhat", "PRICE_DESC"),
            Map.entry("gia cao den thap", "PRICE_DESC"),
            Map.entry("cao den thap", "PRICE_DESC"),
            Map.entry("dat nhat", "PRICE_DESC"),
            Map.entry("dat hon", "PRICE_DESC"),
            Map.entry("cao cap hon", "PRICE_DESC"),
            Map.entry("dien tich lon nhat", "AREA_DESC"),
            Map.entry("rong nhat", "AREA_DESC"),
            Map.entry("dien tich nho nhat", "AREA_ASC"),
            Map.entry("moi nhat", "NEWEST"),
            Map.entry("gan day nhat", "NEWEST"),
            Map.entry("gan nhat", "NEAREST"),
            Map.entry("khoang cach gan nhat", "NEAREST"));

    /**
     * Cụm diễn đạt "càng gần càng tốt" — người dùng muốn ưu tiên khoảng cách gần
     * nhưng KHÔNG nêu bán kính cụ thể, nên chỉ xếp hạng theo khoảng cách, không lọc cứng.
     */
    public static final List<String> NEAREST_PRIORITY_PHRASES = List.of(
            "cang gan cang tot", "cang gan", "gan nhat", "uu tien gan");

    /** Token dừng không mang nghĩa khi tạo từ khoá tự do. */
    public static final List<String> STOPWORDS = List.of(
            "toi", "minh", "em", "anh", "chi", "can", "muon", "tim", "kiem", "thue", "cho", "phong",
            "tro", "can", "ho", "nha", "mot", "co", "la", "va", "voi", "thi", "ma", "nay",
            "do", "co", "khong", "gia", "muc", "khoang", "tam", "tren", "duoi", "tu", "den",
            "trong", "vong", "ban", "kinh", "cach", "gan", "quanh", "khu", "vuc", "tai", "o",
            "m2", "met", "vuong", "km", "m", "trieu", "tr", "nghin", "ngan", "vnd", "dong",
            "cang", "tot", "nhat", "cay", "so", "qua", "rong", "dien", "tich", "hon",
            "nao", "dau", "gi", "sao", "vay", "giup", "gium", "dum", "nhe", "nhi", "duoc",
            "the", "hoac", "cung", "nua",
            "tìm", "kiếm", "phòng", "trọ", "giá", "gần", "cách", "quanh", "khu vực");

    private VietnameseConceptDictionary() {
    }

    private static Map<String, List<String>> buildAmenitySynonyms() {
        Map<String, List<String>> map = new LinkedHashMap<>();
        map.put("AIR_CONDITIONER", List.of(
                "may lanh", "dieu hoa", "dieu hoa nhiet do", "may dieu hoa", "air conditioner", "ac"));
        map.put("PRIVATE_BATHROOM", List.of(
                "wc rieng", "nha ve sinh rieng", "ve sinh rieng", "toilet rieng", "phong tam rieng",
                "nha tam rieng", "wc khong chung"));
        map.put("COOKING_ALLOWED", List.of(
                "nau an", "cho nau an", "duoc nau an", "bep", "nau nuong", "tu nau an"));
        map.put("PARKING", List.of(
                "cho de xe", "de xe", "bai xe", "nha xe", "gara", "chỗ để xe", "cho dau xe",
                "bai giu xe", "noi de xe"));
        map.put("MEZZANINE", List.of(
                "gac lung", "gac xep", "co gac", "gac"));
        // Mã chuẩn cho ban công / nội thất cơ bản. Nếu danh mục Amenities chưa có mã này,
        // tầng tìm kiếm sẽ KHÔNG lọc cứng mà thông báo trung thực (xem AiRoomSearchService).
        map.put("BALCONY", List.of("ban cong", "co ban cong", "balcony"));
        map.put("FURNISHED", List.of(
                "noi that co ban", "co noi that", "noi that", "day du noi that", "furnished"));
        return map;
    }
}
