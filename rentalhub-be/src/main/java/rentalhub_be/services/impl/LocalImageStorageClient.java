package rentalhub_be.services.impl;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Lưu ảnh ngay trên đĩa cục bộ của máy chủ.
 *
 * Dùng làm phương án dự phòng khi Supabase Storage chưa được cấu hình hoặc
 * không truy cập được, giúp tính năng tải ảnh vẫn hoạt động ở môi trường phát triển.
 * Ảnh được phục vụ tại {@code /uploads/**} (xem {@link rentalhub_be.config.WebConfig}).
 */
@Component
public class LocalImageStorageClient {

    private static final Logger logger = LoggerFactory.getLogger(LocalImageStorageClient.class);
    private static final String DELETE_PREFIX = "local-storage://";

    private final Path rootDir;
    private final String publicBaseUrl;

    public LocalImageStorageClient(
            @Value("${app.local-storage.dir:uploads}") String directory,
            @Value("${app.local-storage.public-base-url:http://localhost:8080}") String publicBaseUrl) {
        this.rootDir = Paths.get(directory).toAbsolutePath().normalize();
        this.publicBaseUrl = trimTrailingSlash(publicBaseUrl);
        try {
            Files.createDirectories(this.rootDir);
        } catch (IOException exception) {
            logger.warn("[LocalStorage] Không tạo được thư mục {}: {}", this.rootDir, exception.getMessage());
        }
    }

    public Path rootDir() {
        return rootDir;
    }

    public StoredObject upload(String folder, String fileName, byte[] bytes, String contentType)
            throws IOException {
        String safeFolder = cleanFolder(folder);
        String relativePath = safeFolder + "/" + UUID.randomUUID() + "-" + safeFileName(fileName);
        Path target = rootDir.resolve(relativePath).normalize();

        if (!target.startsWith(rootDir)) {
            throw new IOException("Đường dẫn lưu ảnh không hợp lệ");
        }

        Files.createDirectories(target.getParent());
        Files.write(target, bytes);

        return new StoredObject(
                publicBaseUrl + "/uploads/" + relativePath,
                DELETE_PREFIX + relativePath);
    }

    public void delete(String deleteReference) {
        if (deleteReference == null || !deleteReference.startsWith(DELETE_PREFIX)) {
            return;
        }

        String relativePath = deleteReference.substring(DELETE_PREFIX.length());
        Path target = rootDir.resolve(relativePath).normalize();
        if (!target.startsWith(rootDir)) {
            logger.warn("[LocalStorage] Bỏ qua đường dẫn xoá không hợp lệ");
            return;
        }

        try {
            Files.deleteIfExists(target);
        } catch (IOException exception) {
            logger.warn("[LocalStorage] Không xoá được tệp {}: {}", relativePath, exception.getMessage());
        }
    }

    private static String cleanFolder(String folder) {
        if (folder == null || !folder.matches("[a-zA-Z0-9_-]+(/[a-zA-Z0-9_-]+)*")) {
            throw new IllegalArgumentException("Invalid storage folder");
        }
        return folder;
    }

    private static String safeFileName(String fileName) {
        if (fileName == null || !fileName.matches("[a-zA-Z0-9._-]+")) {
            return "image.jpg";
        }
        return fileName;
    }

    private static String trimTrailingSlash(String value) {
        return value == null ? "" : value.trim().replaceAll("/+$", "");
    }

    public record StoredObject(String url, String deleteReference) {
    }
}
