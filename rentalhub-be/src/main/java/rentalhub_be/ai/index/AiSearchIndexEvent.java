package rentalhub_be.ai.index;

/**
 * Sự kiện đồng bộ chỉ mục AI Search. Chỉ mang {@code type} + {@code id} (id bài đăng/phòng/nhà trọ).
 * Được phát trong cùng giao dịch nghiệp vụ và xử lý SAU khi commit để không ảnh hưởng luồng chính.
 */
public record AiSearchIndexEvent(AiSearchEventType type, Long id) {
}
