package rentalhub_be.services.impl;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Uploads public images to the configured Supabase Storage bucket. */
@Component
public class SupabaseStorageClient {

    private static final Logger logger = LoggerFactory.getLogger(SupabaseStorageClient.class);
    private static final String DELETE_PREFIX = "supabase-storage://";

    private final String projectUrl;
    private final String bucket;
    private final String serviceRoleKey;
    private final RestClient restClient;

    public SupabaseStorageClient(
            @Value("${app.supabase.url:}") String projectUrl,
            @Value("${app.supabase.storage.bucket:img_rental_hub}") String bucket,
            @Value("${app.supabase.service-role-key:}") String serviceRoleKey) {
        this.projectUrl = trimTrailingSlash(projectUrl);
        this.bucket = bucket;
        this.serviceRoleKey = serviceRoleKey;
        this.restClient = RestClient.builder().build();
    }

    public boolean isConfigured() {
        return projectUrl != null && !projectUrl.isBlank()
                && serviceRoleKey != null && !serviceRoleKey.isBlank()
                && !serviceRoleKey.startsWith("sb_publishable_")
                && bucket != null && !bucket.isBlank();
    }

    public StoredObject upload(String folder, String fileName, byte[] bytes, String contentType) {
        if (!isConfigured()) {
            throw new SupabaseStorageException("Chưa cấu hình Supabase Storage");
        }
        String path = cleanFolder(folder) + "/" + UUID.randomUUID() + "-" + safeFileName(fileName);
        try {
            RestClient.RequestBodySpec request = restClient.post()
                    .uri(objectUrl(path))
                    .header("apikey", serviceRoleKey)
                    .header("x-upsert", "false")
                    .contentType(MediaType.parseMediaType(contentType));
            addAuthorizationIfJwt(request);
            request.body(bytes).retrieve().toBodilessEntity();
            return new StoredObject(
                    projectUrl + "/storage/v1/object/public/" + encode(bucket) + "/" + encodePath(path),
                    DELETE_PREFIX + bucket + "/" + path);
        } catch (RestClientException exception) {
            logger.error("[Supabase Storage] Upload lỗi (bucket={}, folder={}): {}", bucket, folder,
                    exception.getMessage());
            throw new SupabaseStorageException("Không tải được ảnh lên Supabase Storage", exception);
        }
    }

    public void delete(String deleteReference) {
        if (deleteReference == null || !deleteReference.startsWith(DELETE_PREFIX)) {
            return;
        }
        if (!isConfigured()) {
            throw new SupabaseStorageException("Chưa cấu hình Supabase Storage");
        }
        String object = deleteReference.substring(DELETE_PREFIX.length());
        int separator = object.indexOf('/');
        if (separator <= 0 || separator == object.length() - 1) {
            logger.warn("[Supabase Storage] Bỏ qua đường dẫn xoá không hợp lệ");
            return;
        }
        String objectBucket = object.substring(0, separator);
        String path = object.substring(separator + 1);
        try {
            RestClient.RequestHeadersSpec<?> request = restClient.delete()
                    .uri(projectUrl + "/storage/v1/object/" + encode(objectBucket) + "/" + encodePath(path))
                    .header("apikey", serviceRoleKey);
            addAuthorizationIfJwt(request);
            request.retrieve().toBodilessEntity();
        } catch (RestClientException exception) {
            logger.warn("[Supabase Storage] Không xoá được object: {}", exception.getMessage());
            throw new SupabaseStorageException("Không xoá được ảnh trên Supabase Storage", exception);
        }
    }

    private String objectUrl(String path) {
        return projectUrl + "/storage/v1/object/" + encode(bucket) + "/" + encodePath(path);
    }

    private void addAuthorizationIfJwt(RestClient.RequestHeadersSpec<?> request) {
        // Legacy service_role keys are JWTs and need Bearer auth. New sb_secret_* API keys
        // are opaque and must only be sent as apikey, not as a JWT Authorization token.
        if (serviceRoleKey.startsWith("eyJ")) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + serviceRoleKey);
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

    private static String encodePath(String path) {
        return java.util.Arrays.stream(path.split("/"))
                .map(SupabaseStorageClient::encode)
                .collect(java.util.stream.Collectors.joining("/"));
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String trimTrailingSlash(String value) {
        return value == null ? "" : value.trim().replaceAll("/+$", "");
    }

    public record StoredObject(String url, String deleteReference) {}

    public static class SupabaseStorageException extends RuntimeException {
        public SupabaseStorageException(String message) { super(message); }
        public SupabaseStorageException(String message, Throwable cause) { super(message, cause); }
    }
}
