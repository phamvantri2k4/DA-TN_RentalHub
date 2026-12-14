package rentalhub_be.ai.chat;

import java.util.List;
import rentalhub_be.ai.nlu.VietnameseTextNormalizer;

/**
 * Chốt chặn phạm vi cuối cùng cho trợ lý tìm phòng.
 *
 * <p>Vấn đề: LLM hay bộ luật dễ gán nhầm {@code SEARCH_ROOM} cho câu lệch chủ đề ("tôi muốn thuê
 * khách sạn", "đi học", "ăn cơm"..., hoặc cả một câu dài nói về việc khác), khiến hệ thống chạy tìm
 * phòng và trả kết quả vô nghĩa. Lớp này kiểm tra <b>tất định trên câu người dùng</b> (không phụ
 * thuộc LLM) và ép về {@code OUT_OF_SCOPE} trước khi tìm kiếm.</p>
 *
 * <p>Các lớp kiểm tra, theo thứ tự ưu tiên:</p>
 * <ol>
 *   <li><b>Loại hình thuê rõ ràng</b> ("phòng trọ", "căn hộ", "chung cư", "nhà nguyên căn"...) →
 *       trong phạm vi, dù câu có nhắc tới thứ khác (vd "phòng trọ gần khách sạn Mường Thanh").</li>
 *   <li><b>Chủ đề chắc chắn ngoài phạm vi</b>: lưu trú ngắn hạn (khách sạn, resort, homestay...) và
 *       các miền khác (ăn uống, học tập, du lịch, mua sắm, sức khỏe, tài chính...). Kiểm trước neo yếu
 *       để "thuê phòng khách sạn" vẫn bị chặn.</li>
 *   <li><b>Neo thuê phòng yếu</b> ("phòng", "trọ", "cọc", "thuê", "tiện ích"...) → trong phạm vi.</li>
 *   <li><b>Câu lọc ngắn</b> (địa danh/giá/diện tích/tiện ích, hoặc có chữ số) → thao tác nối tiếp,
 *       không chặn.</li>
 *   <li><b>Gợi ý khu vực/vị trí</b> ("gần...", "khu vực...", "đại học...") → trong phạm vi.</li>
 *   <li><b>Tổng quát hoá:</b> câu đủ dài mà KHÔNG có bất kỳ tín hiệu thuê phòng nào ở trên → coi là
 *       lệch chủ đề, trả lời mời quay lại tìm phòng thay vì tìm bừa.</li>
 * </ol>
 */
public final class ChatScopeGuard {

    private ChatScopeGuard() {
    }

    private static final String OUT_OF_SCOPE_REPLY = "Mình là trợ lý tìm phòng trọ/căn hộ cho thuê "
            + "của RentalHub nên chỉ hỗ trợ nhu cầu thuê phòng. Bạn muốn tìm phòng trọ, căn hộ hay "
            + "nhà trọ ở khu vực nào?";

    /** Câu ngắn hơn hoặc bằng ngưỡng này được coi là bộ lọc/nối tiếp, không chặn. */
    private static final int SHORT_FILTER_MAX_TOKENS = 4;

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

    /**
     * Dấu hiệu yếu nhưng vẫn đủ cho thấy người dùng đang nói về phòng/thuê phòng. Chỉ dùng SAU khi
     * đã loại loại hình thuê rõ ràng ở bước 1 và các chủ đề ngoài phạm vi ở bước 2, để
     * "thuê phòng khách sạn"/"thuê xe" vẫn bị chặn.
     */
    private static final List<String> WEAK_HOUSING_ANCHORS = List.of(
            "phong", "tro", "thue", "dat coc", "tien coc", "coc", "hop dong thue", "tien phong",
            "gia phong", "dien tich", "phong ngu", "phong don", "noi that", "ve sinh rieng",
            "wc rieng", "may lanh", "dieu hoa", "nong lanh", "may giat", "ban cong", "gac",
            "tim phong", "thue phong", "cho o", "noi o", "mat bang");

    /** Gợi ý đang nói về khu vực/vị trí thuê phòng (dùng cho câu nối tiếp không nhắc "phòng"). */
    private static final List<String> LOCATION_HINTS = List.of(
            "gan", "quanh", "khu vuc", "thanh pho", "tp", "quan", "huyen", "phuong", "duong",
            "dai hoc", "truong", "cao dang", "hoc vien", "ben xe", "cong vien", "trung tam",
            "khu cong nghiep", "kcn");

    /** Câu có nằm ngoài phạm vi tìm/thuê phòng trọ hay không. */
    public static boolean isOutOfScope(String message) {
        if (message == null || message.isBlank()) {
            return false;
        }
        String text = VietnameseTextNormalizer.normalize(message);
        if (text.isBlank()) {
            return false;
        }
        // 1) Loại hình thuê rõ ràng thắng mọi thứ (vd "phòng trọ gần khách sạn" vẫn đúng phạm vi).
        if (containsAny(text, HOUSING_TYPE_ANCHORS)) {
            return false;
        }
        // 2) Chủ đề chắc chắn ngoài phạm vi (lưu trú ngắn hạn hoặc miền khác). Đặt TRƯỚC neo yếu
        //    để "thuê phòng khách sạn", "thuê nhà nghỉ" vẫn bị chặn.
        if (containsAny(text, LODGING_NOT_RENTAL) || containsAny(text, OTHER_DOMAINS)) {
            return true;
        }
        // 3) Neo yếu (nói tới phòng, cọc, thuê, tiện ích...) → trong phạm vi.
        if (containsAny(text, WEAK_HOUSING_ANCHORS)) {
            return false;
        }
        // 4) Câu ngắn (địa danh/giá/diện tích/tiện ích, hoặc có chữ số) → bộ lọc nối tiếp.
        List<String> tokens = VietnameseTextNormalizer.tokens(text);
        if (tokens.size() <= SHORT_FILTER_MAX_TOKENS || tokens.stream().anyMatch(ChatScopeGuard::hasDigit)) {
            return false;
        }
        // 5) Gợi ý khu vực/vị trí (vd "gần đại học Quy Nhơn").
        if (containsAny(text, LOCATION_HINTS)) {
            return false;
        }
        // 6) Câu đủ dài, không có tín hiệu thuê phòng nào → lệch chủ đề.
        return true;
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
