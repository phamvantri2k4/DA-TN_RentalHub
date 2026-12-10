package rentalhub_be.services.impl;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.common.util.ImageFileUtil;
import rentalhub_be.services.AvatarStorageService;

@Service
public class AvatarStorageServiceImpl implements AvatarStorageService {

    private static final Logger logger = LoggerFactory.getLogger(AvatarStorageServiceImpl.class);

    private static final long MAX_FILE_BYTES = 32L * 1024 * 1024;
    private static final int AVATAR_SIZE = 512;
    private static final float JPEG_QUALITY = 0.85f;
    private static final long MAX_IMAGE_PIXELS = 200_000_000L;
    private static final long SAFE_DECODE_PIXELS = 16_000_000L;
    private static final Set<String> SUPPORTED_CONTENT_TYPES = Set.of("image/jpeg", "image/jpg", "image/png");

    private final SupabaseStorageClient supabaseStorageClient;
    private final ImgBbClient imgBbClient;
    private final LocalImageStorageClient localStorageClient;

    public AvatarStorageServiceImpl(SupabaseStorageClient supabaseStorageClient, ImgBbClient imgBbClient,
            LocalImageStorageClient localStorageClient) {
        this.supabaseStorageClient = supabaseStorageClient;
        this.imgBbClient = imgBbClient;
        this.localStorageClient = localStorageClient;
    }

    @Override
    public AvatarUploadResult uploadAvatar(Long userId, MultipartFile file) {
        byte[] jpeg = normalizeToJpeg(file);

        if (supabaseStorageClient.isConfigured()) {
            try {
                SupabaseStorageClient.StoredObject uploaded = supabaseStorageClient.upload(
                        "avatar/" + userId, "avatar-" + userId + ".jpg", jpeg, "image/jpeg");
                logger.info("[Avatar] Đã tải ảnh đại diện của user {} lên Supabase Storage", userId);
                return new AvatarUploadResult(uploaded.url(), uploaded.deleteReference());
            } catch (SupabaseStorageClient.SupabaseStorageException exception) {
                logger.warn("[Avatar] Supabase Storage lỗi ({}), chuyển sang lưu cục bộ",
                        exception.getMessage());
            }
        } else {
            logger.warn("[Avatar] Chưa cấu hình Supabase Storage, lưu ảnh đại diện cục bộ");
        }

        try {
            LocalImageStorageClient.StoredObject stored = localStorageClient.upload(
                    "avatar/" + userId, "avatar-" + userId + ".jpg", jpeg, "image/jpeg");
            logger.info("[Avatar] Đã lưu ảnh đại diện của user {} vào thư mục cục bộ", userId);
            return new AvatarUploadResult(stored.url(), stored.deleteReference());
        } catch (IOException exception) {
            logger.error("[Avatar] Lưu ảnh cục bộ thất bại: {}", exception.getMessage());
            throw storageFailed();
        }
    }

    @Override
    @Async
    public void deleteAvatar(String deleteUrl) {
        if (deleteUrl == null || deleteUrl.isBlank()) {
            return;
        }

        try {
            if (deleteUrl.startsWith("supabase-storage://")) {
                supabaseStorageClient.delete(deleteUrl);
            } else if (deleteUrl.startsWith("local-storage://")) {
                localStorageClient.delete(deleteUrl);
            } else if (deleteUrl.startsWith("http://") || deleteUrl.startsWith("https://")) {
                // Hỗ trợ dọn avatar ImgBB cũ sau khi thay avatar bằng ảnh Supabase mới.
                imgBbClient.delete(deleteUrl);
            }
        } catch (SupabaseStorageClient.SupabaseStorageException exception) {
            logger.warn("[Avatar] Không xoá được ảnh cũ trên Supabase Storage: {}", exception.getMessage());
        } catch (ImgBbClient.ImgBbException exception) {
            logger.warn("[Avatar] Không xoá được ảnh cũ trên ImgBB ({}): {}",
                    ImgBbClient.maskToken(deleteUrl), exception.getMessage());
        }
    }

    @Override
    @Async
    public void prewarm() {
        // Supabase Storage không yêu cầu prewarm; giữ phương thức để tương thích với luồng gọi hiện có.
    }

    private byte[] normalizeToJpeg(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new AppException(ErrorCode.AVATAR_FILE_EMPTY,
                    "Vui lòng chọn ảnh để cập nhật", HttpStatus.BAD_REQUEST);
        }
        if (file.getSize() > MAX_FILE_BYTES) {
            throw new AppException(ErrorCode.AVATAR_FILE_TOO_LARGE,
                    "Ảnh vượt quá dung lượng cho phép (tối đa 32MB)", HttpStatus.PAYLOAD_TOO_LARGE);
        }

        String contentType = file.getContentType();
        if (contentType == null || !SUPPORTED_CONTENT_TYPES.contains(contentType.toLowerCase())) {
            throw new AppException(ErrorCode.AVATAR_FILE_UNSUPPORTED,
                    "Chỉ hỗ trợ ảnh định dạng JPG hoặc PNG", HttpStatus.BAD_REQUEST);
        }

        BufferedImage original = readImage(file);

        BufferedImage square = new BufferedImage(AVATAR_SIZE, AVATAR_SIZE, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = square.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, AVATAR_SIZE, AVATAR_SIZE);

            int side = Math.min(original.getWidth(), original.getHeight());
            int x = (original.getWidth() - side) / 2;
            int y = (original.getHeight() - side) / 2;
            graphics.drawImage(original, 0, 0, AVATAR_SIZE, AVATAR_SIZE, x, y, x + side, y + side, null);
        } finally {
            graphics.dispose();
        }

        return encodeJpeg(square);
    }

    private BufferedImage readImage(MultipartFile file) {
        try {
            return ImageFileUtil.read(file, MAX_IMAGE_PIXELS, SAFE_DECODE_PIXELS);
        } catch (ImageFileUtil.ImageReadException exception) {
            if (exception.isTooLarge()) {
                throw new AppException(ErrorCode.AVATAR_IMAGE_INVALID,
                        "Ảnh có kích thước quá lớn để xử lý. Vui lòng chọn ảnh khác", HttpStatus.BAD_REQUEST);
            }
            logger.warn("[Avatar] Không đọc được tệp ảnh tải lên: {}", exception.getMessage());
            throw invalidImage();
        }
    }

    private AppException invalidImage() {
        return new AppException(ErrorCode.AVATAR_IMAGE_INVALID,
                "Tệp đã chọn không phải ảnh hợp lệ", HttpStatus.BAD_REQUEST);
    }

    private byte[] encodeJpeg(BufferedImage image) {
        try {
            return ImageFileUtil.encodeJpeg(image, JPEG_QUALITY);
        } catch (IOException exception) {
            logger.error("[Avatar] Không mã hoá được ảnh JPEG: {}", exception.getMessage());
            throw storageFailed();
        }
    }

    private AppException storageUnavailable() {
        return new AppException(ErrorCode.AVATAR_STORAGE_UNAVAILABLE,
                "Supabase Storage chưa được cấu hình. Vui lòng thử lại sau.", HttpStatus.SERVICE_UNAVAILABLE);
    }

    private AppException storageFailed() {
        return new AppException(ErrorCode.AVATAR_STORAGE_FAILED,
                "Không tải được ảnh lên. Vui lòng thử lại sau", HttpStatus.BAD_GATEWAY);
    }
}
