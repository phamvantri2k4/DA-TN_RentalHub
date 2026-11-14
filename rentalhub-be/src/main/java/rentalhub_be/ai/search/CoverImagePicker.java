package rentalhub_be.ai.search;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Chọn ảnh bìa hợp lệ cho kết quả AI Search.
 *
 * <p>Ảnh phải thuộc đúng phòng đang hiển thị. Các trường hợp bị loại: URL rỗng, data-URI,
 * ảnh đại diện/QR/logo, và đặc biệt là ảnh của phòng khác — tên file do hệ thống lưu trữ
 * sinh ra theo dạng {@code room-<roomId>-<timestamp>.jpg}, nên nếu phần {@code room-<id>}
 * không khớp phòng hiện tại thì đó là ảnh mượn từ tin khác. Khi không có ảnh hợp lệ, trả về
 * placeholder thống nhất của RentalHub thay vì ảnh ngẫu nhiên.
 */
public final class CoverImagePicker {

    /** Placeholder thống nhất, được phục vụ từ thư mục public của frontend. */
    public static final String PLACEHOLDER = "/assets/images/room-placeholder.svg";

    private static final Pattern ROOM_FILE_PATTERN =
            Pattern.compile("room-(\\d+)-", Pattern.CASE_INSENSITIVE);

    private static final Pattern IMAGE_EXTENSION =
            Pattern.compile("\\.(jpe?g|png|webp|gif|avif|svg)$", Pattern.CASE_INSENSITIVE);

    /** Dấu hiệu của ảnh không phải ảnh phòng (avatar, QR, logo, icon…). */
    private static final Set<String> BLOCKED_MARKERS = Set.of(
            "avatar", "gravatar", "ui-avatars", "qrcode", "qr-code", "qr_code", "qrserver",
            "/qr.", "qr.png", "qr.jpg", "qr.jpeg", "favicon", "/icon", "/logo", "icon-",
            "-icon", "logo-", "-logo", "banner", "default-image", "no-image", "placeholder");

    private CoverImagePicker() {
    }

    /**
     * Trả về URL ảnh hợp lệ đầu tiên trong danh sách ứng viên (đã sắp theo sortOrder),
     * hoặc placeholder nếu không có ảnh nào dùng được.
     */
    public static String pickOrPlaceholder(Long roomId, List<String> candidates) {
        if (candidates != null) {
            for (String candidate : candidates) {
                if (isUsable(roomId, candidate)) {
                    return candidate.trim();
                }
            }
        }
        return PLACEHOLDER;
    }

    /** Kiểm tra một URL ảnh có thực sự dùng được cho phòng {@code roomId} hay không. */
    public static boolean isUsable(Long roomId, String imageUrl) {
        if (imageUrl == null || imageUrl.isBlank() || roomId == null) {
            return false;
        }
        String url = imageUrl.trim();
        String lower = url.toLowerCase(Locale.ROOT);

        if (lower.startsWith("data:") || lower.startsWith("javascript:")
                || lower.startsWith("vbscript:")) {
            return false;
        }
        // Chỉ chấp nhận URL tuyệt đối http(s) hoặc đường dẫn nội bộ bắt đầu bằng "/".
        if (!(lower.startsWith("http://") || lower.startsWith("https://")
                || (lower.startsWith("/") && !lower.startsWith("//")))) {
            return false;
        }
        for (String marker : BLOCKED_MARKERS) {
            if (lower.contains(marker)) {
                return false;
            }
        }

        // URL có tên file room-<id>-...: id phải trùng phòng hiện tại.
        Matcher matcher = ROOM_FILE_PATTERN.matcher(lower);
        if (matcher.find() && !matcher.group(1).equals(String.valueOf(roomId))) {
            return false;
        }

        // Kiểm tra phần mở rộng nếu URL có đuôi file (ảnh phòng phải là định dạng ảnh).
        String path = lower;
        int queryIndex = path.indexOf('?');
        if (queryIndex >= 0) {
            path = path.substring(0, queryIndex);
        }
        int slashIndex = path.lastIndexOf('/');
        String fileName = slashIndex >= 0 ? path.substring(slashIndex + 1) : path;
        if (fileName.contains(".") && !IMAGE_EXTENSION.matcher(fileName).find()) {
            return false;
        }
        return true;
    }
}
