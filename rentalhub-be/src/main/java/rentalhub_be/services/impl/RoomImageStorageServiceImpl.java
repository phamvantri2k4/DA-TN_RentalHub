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
import rentalhub_be.services.RoomImageStorageService;

@Service
public class RoomImageStorageServiceImpl implements RoomImageStorageService {

    private static final Logger logger = LoggerFactory.getLogger(RoomImageStorageServiceImpl.class);

    private static final long MAX_FILE_BYTES = 32L * 1024 * 1024;
    private static final int MAX_IMAGE_EDGE = 1920;
    private static final float JPEG_QUALITY = 0.85f;
    private static final long MAX_IMAGE_PIXELS = 200_000_000L;
    private static final long SAFE_DECODE_PIXELS = 16_000_000L;
    private static final Set<String> SUPPORTED_CONTENT_TYPES = Set.of("image/jpeg", "image/jpg", "image/png");

    private final SupabaseStorageClient supabaseStorageClient;
    private final ImgBbClient imgBbClient;
    private final LocalImageStorageClient localStorageClient;

    public RoomImageStorageServiceImpl(SupabaseStorageClient supabaseStorageClient, ImgBbClient imgBbClient,
            LocalImageStorageClient localStorageClient) {
        this.supabaseStorageClient = supabaseStorageClient;
        this.imgBbClient = imgBbClient;
        this.localStorageClient = localStorageClient;
    }

    @Override
    public StoredImage upload(Long roomId, MultipartFile file) {
        byte[] jpeg = normalizeToJpeg(file);

        if (supabaseStorageClient.isConfigured()) {
            try {
                SupabaseStorageClient.StoredObject uploaded = supabaseStorageClient.upload(
                        "rooms/" + roomId, "room-" + roomId + ".jpg", jpeg, "image/jpeg");
                logger.info("[RoomImage] Đã tải ảnh cho phòng {} lên Supabase Storage", roomId);
                return new StoredImage(uploaded.url(), uploaded.deleteReference());
            } catch (SupabaseStorageClient.SupabaseStorageException exception) {
                logger.warn("[RoomImage] Supabase Storage lỗi ({}), chuyển sang lưu cục bộ",
                        exception.getMessage());
            }
        } else {
            logger.warn("[RoomImage] Chưa cấu hình Supabase Storage, lưu ảnh phòng cục bộ");
        }

        try {
            LocalImageStorageClient.StoredObject stored = localStorageClient.upload(
                    "rooms/" + roomId, "room-" + roomId + ".jpg", jpeg, "image/jpeg");
            logger.info("[RoomImage] Đã lưu ảnh cho phòng {} vào thư mục cục bộ", roomId);
            return new StoredImage(stored.url(), stored.deleteReference());
        } catch (IOException exception) {
            logger.error("[RoomImage] Lưu ảnh cục bộ thất bại: {}", exception.getMessage());
            throw storageFailed();
        }
    }

    @Override
    @Async
    public void delete(String deleteUrl) {
        if (deleteUrl == null || deleteUrl.isBlank()) {
            return;
        }

        try {
            if (deleteUrl.startsWith("supabase-storage://")) {
                supabaseStorageClient.delete(deleteUrl);
            } else if (deleteUrl.startsWith("local-storage://")) {
                localStorageClient.delete(deleteUrl);
            } else if (deleteUrl.startsWith("http://") || deleteUrl.startsWith("https://")) {
                // Tương thích với các ảnh ImgBB đã lưu trước khi chuyển sang Supabase.
                imgBbClient.delete(deleteUrl);
            }
        } catch (SupabaseStorageClient.SupabaseStorageException exception) {
            logger.warn("[RoomImage] Không xoá được ảnh trên Supabase Storage: {}", exception.getMessage());
        } catch (ImgBbClient.ImgBbException exception) {
            logger.warn("[RoomImage] Không xoá được ảnh cũ trên ImgBB ({}): {}",
                    ImgBbClient.maskToken(deleteUrl), exception.getMessage());
        }
    }

    private byte[] normalizeToJpeg(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new AppException(ErrorCode.ROOM_IMAGE_FILE_EMPTY,
                    "Vui lòng chọn ảnh để tải lên", HttpStatus.BAD_REQUEST);
        }
        if (file.getSize() > MAX_FILE_BYTES) {
            throw new AppException(ErrorCode.ROOM_IMAGE_FILE_TOO_LARGE,
                    "Ảnh vượt quá dung lượng cho phép (tối đa 32MB)", HttpStatus.PAYLOAD_TOO_LARGE);
        }

        String contentType = file.getContentType();
        if (contentType == null || !SUPPORTED_CONTENT_TYPES.contains(contentType.toLowerCase())) {
            throw new AppException(ErrorCode.ROOM_IMAGE_FILE_UNSUPPORTED,
                    "Chỉ hỗ trợ ảnh định dạng JPG hoặc PNG", HttpStatus.BAD_REQUEST);
        }

        BufferedImage original = readImage(file);
        int width = original.getWidth();
        int height = original.getHeight();
        double scale = Math.min(1.0, (double) MAX_IMAGE_EDGE / Math.max(width, height));
        int targetWidth = Math.max(1, (int) Math.round(width * scale));
        int targetHeight = Math.max(1, (int) Math.round(height * scale));

        BufferedImage resized = new BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = resized.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, targetWidth, targetHeight);
            graphics.drawImage(original, 0, 0, targetWidth, targetHeight, null);
        } finally {
            graphics.dispose();
        }

        return encodeJpeg(resized);
    }

    private BufferedImage readImage(MultipartFile file) {
        try {
            return ImageFileUtil.read(file, MAX_IMAGE_PIXELS, SAFE_DECODE_PIXELS);
        } catch (ImageFileUtil.ImageReadException exception) {
            if (exception.isTooLarge()) {
                throw new AppException(ErrorCode.ROOM_IMAGE_INVALID,
                        "Ảnh có kích thước quá lớn để xử lý. Vui lòng chọn ảnh khác", HttpStatus.BAD_REQUEST);
            }
            logger.warn("[RoomImage] Không đọc được tệp ảnh tải lên: {}", exception.getMessage());
            throw invalidImage();
        }
    }

    private AppException invalidImage() {
        return new AppException(ErrorCode.ROOM_IMAGE_INVALID,
                "Tệp đã chọn không phải ảnh hợp lệ", HttpStatus.BAD_REQUEST);
    }

    private byte[] encodeJpeg(BufferedImage image) {
        try {
            return ImageFileUtil.encodeJpeg(image, JPEG_QUALITY);
        } catch (IOException exception) {
            logger.error("[RoomImage] Không mã hoá được ảnh JPEG: {}", exception.getMessage());
            throw storageFailed();
        }
    }

    private AppException storageUnavailable() {
        return new AppException(ErrorCode.ROOM_IMAGE_STORAGE_UNAVAILABLE,
                "Supabase Storage chưa được cấu hình. Vui lòng thử lại sau.", HttpStatus.SERVICE_UNAVAILABLE);
    }

    private AppException storageFailed() {
        return new AppException(ErrorCode.ROOM_IMAGE_STORAGE_FAILED,
                "Không tải được ảnh lên. Vui lòng thử lại sau", HttpStatus.BAD_GATEWAY);
    }
}
