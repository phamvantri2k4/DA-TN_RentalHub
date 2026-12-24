package rentalhub_be.ai.chat;

import java.util.List;
import java.util.Set;
import rentalhub_be.ai.nlu.VietnameseConceptDictionary;
import rentalhub_be.ai.nlu.VietnameseTextNormalizer;

/**
 * Chốt chặn phạm vi cuối cùng cho trợ lý tìm phòng.
 *
 * <p>Nguyên tắc: <b>mặc định chặn, chỉ cho qua khi có bằng chứng dương</b> về nhu cầu thuê
 * phòng. Địa danh, chữ số, tiện ích hoặc một câu ngắn đơn lẻ không đủ để biến câu hỏi ngoài chủ đề
 * ("quán nước ở Quy Nhơn", "quán cà phê có máy lạnh"...) thành tìm phòng.</p>
 *
 * <p>Các lớp kiểm tra, theo thứ tự ưu tiên:</p>
 * <ol>
 *   <li><b>Loại hình thuê rõ ràng</b> ("phòng trọ", "căn hộ", "chung cư", "nhà nguyên căn"...) →
 *       trong phạm vi, dù câu có nhắc tới thứ khác (vd "phòng trọ gần khách sạn Mường Thanh").</li>
 *   <li><b>Loại phòng không cho thuê</b> (phòng ăn, phòng tắm...), trừ khi cụm đứng ngay sau "có"
 *       như thuộc tính tiện ích của phòng đang thuê.</li>
 *   <li><b>"phòng có &lt;X&gt;"</b>: chỉ hợp lệ khi X là thuộc tính/tiện ích thuê phòng đã biết.</li>
 *   <li><b>Chủ đề chắc chắn ngoài phạm vi</b>: lưu trú ngắn hạn (khách sạn, resort, homestay...)
 *       và các miền khác (ăn uống, học tập, du lịch, mua sắm, sức khỏe, tài chính...).</li>
 *   <li><b>Lời chào thuần túy</b> → trong phạm vi.</li>
 *   <li><b>Chủ thể thuê phòng</b> ("phòng", "trọ", "thuê" + ngữ cảnh hợp lệ, cọc, hợp đồng...)
 *       → trong phạm vi; "phòng" đi với danh từ lạ ("phòng massage", "phòng sinh hoạt"...) không
 *       được tính.</li>
 *   <li><b>Bộ lọc follow-up thuần túy</b>: chỉ gồm từ khóa giá/diện tích/tiện ích/địa danh/lời chào,
 *       không chứa nội dung chủ đề khác → trong phạm vi.</li>
 *   <li><b>Còn lại</b> → ngoài phạm vi.</li>
 * </ol>
 */
public final class ChatScopeGuard {

    private ChatScopeGuard() {
    }

    private static final String OUT_OF_SCOPE_REPLY = "Mình là trợ lý tìm phòng trọ/căn hộ cho thuê "
            + "của RentalHub nên chỉ hỗ trợ nhu cầu thuê phòng. Bạn muốn tìm phòng trọ, căn hộ hay "
            + "nhà trọ ở khu vực nào?";

    /** Loại phòng không thuộc dịch vụ thuê phòng trọ/căn hộ (giới hạn, không mở rộng tùy ý). */
    private static final List<String> NON_RENTAL_ROOMS = List.of(
            "phong an", "phong tam", "phong ve sinh", "phong khach", "phong bep", "phong hoc",
            "phong thi", "phong hop", "phong lam viec", "phong thi nghiem", "phong tra",
            "phong karaoke", "phong net", "phong kham");

    /** Nơi lưu trú ngắn hạn / dịch vụ KHÔNG phải phòng trọ - căn hộ cho thuê dài hạn. */
    private static final List<String> LODGING_NOT_RENTAL = List.of(
            "khach san", "resort", "nha nghi", "nha khach", "homestay", "hostel",
            "phong nghi", "phong khach san", "nghi duong", "hotel", "motel");

    /** Nhu cầu rõ ràng không liên quan tới thuê phòng. */
    private static final List<String> OTHER_DOMAINS = List.of(
            // Ăn uống (khác "nấu ăn" - vốn là tiện ích phòng)
            "an com", "an uong", "an sang", "an trua", "an toi", "di an", "dat mon", "goi do an",
            "nau an", "nau pho", "cong thuc nau",
            // Học tập
            "di hoc", "hoc bai", "hoc them", "dang ky hoc", "nhap hoc", "luyen thi", "du hoc",
            "hoc tieng", "hoc lai xe",
            // Mua sắm / du lịch / đi lại
            "mua sam", "mua do", "mua nha", "ban nha", "mua dat", "mua dien thoai", "mua may tinh",
            "laptop", "do dien tu", "du lich", "ve may bay", "dat ve", "book ve",
            "taxi", "xe bus", "xe khach", "thue xe",
            // Sức khỏe / thể thao / giải trí
            "giam can", "tang can", "kham benh", "benh vien", "chua benh", "thuoc",
            "tap gym", "phong gym", "gym", "yoga", "spa", "cat toc", "tap boi",
            "bong ro", "bong da", "cau long", "pickleball", "xem phim", "choi game", "choi guitar",
            "nghe nhac", "am nhac", "hen ho", "yeu duong", "nuoi meo", "nuoi cho", "nuoi thu cung",
            // Tài chính / chủ đề chung
            "ngan hang", "vay tien", "chuyen tien", "bitcoin", "chung khoan", "gia vang",
            "lap trinh", "viet code", "code python", "python", "javascript",
            "thoi tiet", "du bao thoi tiet", "chinh tri", "tong thong",
            "dich thuat", "bai hat", "game", "toan hoc", "phuong trinh", "tin tuc", "thoi su");

    /** Dấu hiệu CHẮC CHẮN là nhu cầu thuê phòng trọ / căn hộ (loại hình nhà ở cho thuê dài hạn). */
    private static final List<String> HOUSING_TYPE_ANCHORS = List.of(
            "phong tro", "nha tro", "can ho", "chung cu", "ky tuc xa", "o ghep",
            "nha nguyen can", "phong cho thue", "cho thue phong", "nha cho thue");

    /** Thuộc tính/tiện ích dùng để xác nhận "phòng có &lt;X&gt;" hợp lệ. */
    private static final List<String> WEAK_HOUSING_ANCHORS = List.of(
            "phong", "tro", "thue", "dat coc", "tien coc", "coc", "hop dong thue", "tien phong",
            "gia phong", "dien tich", "phong ngu", "phong don", "noi that", "ve sinh rieng",
            "wc rieng", "may lanh", "dieu hoa", "nong lanh", "may giat", "ban cong", "gac",
            "tim phong", "thue phong", "cho o", "noi o", "mat bang");

    /** Cụm nhiều từ thể hiện rõ nhu cầu thuê phòng. */
    private static final List<String> RENTAL_SUBJECT_PHRASES = List.of(
            "dat coc", "tien coc", "hop dong thue", "tien phong", "gia phong",
            "tim phong", "thue phong", "cho o", "noi o", "mat bang");

    /** Từ được phép đứng ngay sau "phòng"/"trọ"/"thuê" để không biến thành chủ thể lạ. */
    private static final Set<String> ALLOWED_AFTER_RENTAL_WORD = Set.copyOf(List.of(
            // vị trí / thời gian / hư từ
            "o", "tai", "gan", "quanh", "khu", "vuc", "thanh", "pho", "tp", "huyen", "phuong",
            "duong", "dai", "hoc", "truong", "cao", "dang", "vien", "ben", "xe", "cong", "trung",
            "tam", "kcn", "trong", "ngoai", "tren", "duoi", "canh", "sau", "truoc", "xa", "day",
            "nay", "mai", "khong", "co", "nao", "dau", "gi", "sao", "duoc", "the", "la",
            "mot", "cai", "nhung", "va", "hoac", "voi", "nhe", "nhi", "a", "oi", "thi", "bao",
            "nhieu", "cho",
            // nhu cầu / tiêu chí thuê
            "tro", "thue", "dat", "coc", "tien", "gia", "phong", "nha", "can", "ho", "chung",
            "cu", "ky", "tuc", "ghep", "nguyen", "gap", "luc", "tuan", "thang", "nam", "ngay",
            "hom", "trieu", "tr", "nghin", "ngan", "vnd", "dong", "re", "thap", "hon", "nhat",
            "binh", "dan", "tiet", "kiem", "vua", "tui", "vip", "sang", "moi", "rong", "nho",
            "dien", "tich", "m2", "met", "vuong", "km", "m",
            // mô tả phòng / tiện ích
            "dep", "xinh", "sach", "thoang", "mat", "yen", "tinh", "an", "ninh", "rieng", "don",
            "ngu", "hep", "be", "lon", "tret", "go", "ac", "view", "huong", "tang", "lau", "sot",
            "cu", "may", "lanh", "dieu", "hoa", "nong", "giat", "ban", "gac", "noi", "that", "ve",
            "wc", "de", "bep", "nau", "tu"));

    /** Từ khóa bộ lọc follow-up hợp lệ (không gồm động từ tìm kiếm/đại từ chủ ngữ). */
    private static final Set<String> PURE_FILTER_WORDS = Set.copyOf(List.of(
            // giá / diện tích / sắp xếp
            "duoi", "tren", "khoang", "tam", "trieu", "tr", "nghin", "ngan", "vnd", "dong",
            "gia", "re", "cao", "thap", "hon", "nhat", "cang", "tot", "nua", "qua", "it", "thieu",
            "binh", "dan", "sinh", "vien", "hoc", "tiet", "kiem", "vua", "tui", "tien", "vip",
            "sang", "trong", "moi", "day", "cach", "quanh", "rong", "nho", "dien", "tich", "m2",
            "met", "vuong", "km", "m", "gap", "luc", "tuan", "thang", "nam", "ngay", "hom", "mai",
            "khi",
            // hư từ / câu hỏi
            "co", "khong", "nao", "dau", "gi", "sao", "vay", "duoc", "the", "la", "mot", "cai",
            "nhung", "va", "hoac", "voi", "nhe", "nhi", "a", "oi", "thi", "bao", "nhieu", "nay",
            "do",
            // từ khóa tiện ích / thuộc tính
            "may", "lanh", "dieu", "hoa", "nong", "giat", "ban", "cong", "gac", "noi", "that",
            "ve", "rieng", "wc", "de", "xe", "bep", "nau", "an", "tu", "huong"));

    /** Cụm mở đầu một mệnh đề địa danh/bộ lọc vị trí. */
    private static final List<String> LOCATION_CUES = List.of(
            "o", "tai", "gan", "quanh", "khu vuc", "thanh pho", "tp", "quan", "huyen", "phuong",
            "duong", "dai hoc", "truong", "cao dang", "hoc vien", "ben xe", "cong vien",
            "trung tam", "khu cong nghiep", "kcn");

    /** Cụm địa điểm không được hợp lệ hóa thành "gần ..." để tránh lọt câu hỏi quán/dịch vụ. */
    private static final List<String> OFF_TOPIC_VENUE_PHRASES = List.of(
            "quan nuoc", "quan an", "quan uong", "quan cafe", "quan ca phe", "ca phe", "cafe",
            "nha hang", "sieu thi", "quan bia", "bia hoi", "tra sua", "quan com", "quan pho",
            "quan bun", "quan mi", "quan chay", "quan nhau", "quan tra", "quan net", "massage",
            "karaoke", "bida", "billiard", "xem phim", "choi game", "gym", "yoga", "spa");

    /** Đại từ/động từ ý định không thể nằm trong một mệnh đề địa danh thuần túy. */
    private static final Set<String> NON_LOCATION_INTENT_WORDS = Set.of(
            "toi", "minh", "em", "anh", "chi", "ban", "muon", "tim", "kiem", "can", "hoi",
            "giup", "gium", "dum", "thich", "thue");

    /** Câu có nằm ngoài phạm vi tìm/thuê phòng trọ hay không. */
    public static boolean isOutOfScope(String message) {
        if (message == null || message.isBlank()) {
            return false;
        }
        String text = VietnameseTextNormalizer.normalize(message);
        if (text.isBlank()) {
            return false;
        }
        List<String> tokens = VietnameseTextNormalizer.tokens(text);
        // 1) Loại hình thuê rõ ràng thắng mọi thứ (vd "phòng trọ gần khách sạn" vẫn đúng phạm vi).
        if (containsAny(text, HOUSING_TYPE_ANCHORS)) {
            return false;
        }
        // 2) Loại phòng không cho thuê (phòng ăn, phòng tắm...). Ngoại lệ: cụm đứng ngay sau
        //    "có" là thuộc tính tiện ích của phòng đang thuê, xét theo từng lần xuất hiện.
        if (hasNonRentalRoomOutsideCo(tokens)) {
            return true;
        }
        // 3) "phòng có <X>": chỉ hợp lệ khi <X> có bằng chứng là thuộc tính/tiện ích thuê phòng.
        String roomAttributes = roomAttributesAfterPhongCo(tokens);
        if (roomAttributes != null) {
            return !isKnownRoomAttribute(roomAttributes, tokens);
        }
        // 4) Chủ đề chắc chắn ngoài phạm vi (lưu trú ngắn hạn hoặc miền khác).
        if (containsAny(text, LODGING_NOT_RENTAL) || containsAny(text, OTHER_DOMAINS)) {
            return true;
        }
        // 5) Lời chào thuần túy.
        if (AiChatPlanner.isGreeting(text)) {
            return false;
        }
        // 6) Có chủ thể thuê phòng hợp lệ → trong phạm vi.
        if (hasRentalSubject(text, tokens)) {
            return false;
        }
        // 7) Không có chủ thể thuê phòng: chỉ cho qua nếu là bộ lọc follow-up thuần túy.
        return !isPureRentalFilter(text, tokens);
    }

    private static boolean hasRentalSubject(String text, List<String> tokens) {
        if (containsAny(text, RENTAL_SUBJECT_PHRASES)) {
            return true;
        }
        for (int index = 0; index < tokens.size(); index++) {
            String token = tokens.get(index);
            if (!"phong".equals(token) && !"tro".equals(token) && !"thue".equals(token)) {
                continue;
            }
            String next = index + 1 < tokens.size() ? tokens.get(index + 1) : null;
            if (next == null || hasDigit(next) || ALLOWED_AFTER_RENTAL_WORD.contains(next)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isPureRentalFilter(String text, List<String> tokens) {
        boolean signal = hasRentalAttributePhrase(text);
        int index = 0;
        while (index < tokens.size()) {
            String token = tokens.get(index);
            if (hasDigit(token)) {
                signal = true;
                index++;
                continue;
            }
            int aliasLength = aliasTokenLengthAt(tokens, index);
            if (aliasLength > 0) {
                signal = true;
                index += aliasLength;
                continue;
            }
            int cueLength = locationCueLengthAt(tokens, index);
            if (cueLength > 0) {
                if (!isValidLocationClause(tokens, index)) {
                    return false;
                }
                signal = true;
                index = tokens.size();
                continue;
            }
            if (!PURE_FILTER_WORDS.contains(token)) {
                return false;
            }
            index++;
        }
        return signal;
    }

    private static boolean isValidLocationClause(List<String> tokens, int startIndex) {
        for (int index = startIndex; index < tokens.size(); index++) {
            if (NON_LOCATION_INTENT_WORDS.contains(tokens.get(index))) {
                return false;
            }
        }
        String clauseText = String.join(" ", tokens.subList(startIndex, tokens.size()));
        if (containsAny(clauseText, NON_RENTAL_ROOMS)
                || containsAny(clauseText, LODGING_NOT_RENTAL)
                || containsAny(clauseText, OTHER_DOMAINS)
                || containsAny(clauseText, OFF_TOPIC_VENUE_PHRASES)
                || hasRentalAttributePhrase(clauseText)) {
            return false;
        }
        return true;
    }

    private static int aliasTokenLengthAt(List<String> tokens, int startIndex) {
        for (String alias : CriteriaGuard.LOCATION_ALIASES.keySet()) {
            List<String> aliasTokens = VietnameseTextNormalizer.tokens(alias);
            if (matchesAt(tokens, startIndex, aliasTokens)) {
                return aliasTokens.size();
            }
        }
        return 0;
    }

    private static int locationCueLengthAt(List<String> tokens, int startIndex) {
        for (String cue : LOCATION_CUES) {
            List<String> cueTokens = VietnameseTextNormalizer.tokens(cue);
            if (matchesAt(tokens, startIndex, cueTokens)) {
                // Một mình "gần"/"ở"... không phải bộ lọc có nghĩa.
                return startIndex + cueTokens.size() < tokens.size() ? cueTokens.size() : 0;
            }
        }
        return 0;
    }

    private static boolean hasRentalAttributePhrase(String text) {
        for (List<String> synonyms : VietnameseConceptDictionary.AMENITY_SYNONYMS.values()) {
            if (containsAny(text, synonyms)) {
                return true;
            }
        }
        return containsAny(text, List.of(
                "dien tich", "noi that", "ve sinh rieng", "wc rieng", "may lanh", "dieu hoa",
                "nong lanh", "may giat", "ban cong", "gac", "phong ngu", "phong don"));
    }

    private static boolean hasNonRentalRoomOutsideCo(List<String> tokens) {
        for (String phrase : NON_RENTAL_ROOMS) {
            List<String> phraseTokens = VietnameseTextNormalizer.tokens(phrase);
            for (int index = 0; index + phraseTokens.size() <= tokens.size(); index++) {
                if (matchesAt(tokens, index, phraseTokens)
                        && (index == 0 || !"co".equals(tokens.get(index - 1)))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean matchesAt(List<String> tokens, int start, List<String> phraseTokens) {
        if (phraseTokens.isEmpty() || start + phraseTokens.size() > tokens.size()) {
            return false;
        }
        for (int offset = 0; offset < phraseTokens.size(); offset++) {
            if (!phraseTokens.get(offset).equals(tokens.get(start + offset))) {
                return false;
            }
        }
        return true;
    }

    private static String roomAttributesAfterPhongCo(List<String> tokens) {
        for (int index = 0; index + 1 < tokens.size(); index++) {
            if ("phong".equals(tokens.get(index)) && "co".equals(tokens.get(index + 1))) {
                return String.join(" ", tokens.subList(index + 2, tokens.size()));
            }
        }
        return null;
    }

    private static boolean isKnownRoomAttribute(String attributes, List<String> tokens) {
        if (attributes.isBlank()) {
            return false;
        }
        for (List<String> synonyms : VietnameseConceptDictionary.AMENITY_SYNONYMS.values()) {
            if (containsAny(attributes, synonyms)) {
                return true;
            }
        }
        if (tokens.stream().anyMatch(ChatScopeGuard::hasDigit)) {
            return true;
        }
        for (String anchor : WEAK_HOUSING_ANCHORS) {
            if (!"phong".equals(anchor) && VietnameseTextNormalizer.containsPhrase(attributes, anchor)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Ép kế hoạch về {@code OUT_OF_SCOPE} khi câu ngoài phạm vi. Giữ nguyên kế hoạch nếu nó đã là
     * out-of-scope hoặc câu thuộc phạm vi thuê phòng.
     */
    public static ChatPlan enforce(String message, ChatPlan plan) {
        if (plan == null) {
            return null;
        }
        if (plan.intent() == ChatIntent.OUT_OF_SCOPE) {
            return plan;
        }
        if (!isOutOfScope(message)) {
            return plan;
        }
        return new ChatPlan(ChatIntent.OUT_OF_SCOPE, false, message,
                null, null, null, null, null, null, List.of(), null, null, OUT_OF_SCOPE_REPLY);
    }

    private static boolean hasDigit(String token) {
        for (int index = 0; index < token.length(); index++) {
            if (Character.isDigit(token.charAt(index))) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsAny(String normalizedText, List<String> phrases) {
        for (String phrase : phrases) {
            if (VietnameseTextNormalizer.containsPhrase(normalizedText, phrase)) {
                return true;
            }
        }
        return false;
    }
}
