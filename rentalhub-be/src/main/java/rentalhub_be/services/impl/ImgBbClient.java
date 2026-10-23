package rentalhub_be.services.impl;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.json.JsonMapper;

/** Thin, reusable client for uploading and deleting images through ImgBB. */
@Component
public class ImgBbClient {

    private static final Logger logger = LoggerFactory.getLogger(ImgBbClient.class);

    private static final long PREWARM_COOLDOWN_MILLIS = 10_000L;
    private static final String IMGBB_DELETE_ENDPOINT = "https://ibb.co/json";
    private static final String BROWSER_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/133.0.0.0 Safari/537.36";
    private static final Pattern AUTH_TOKEN_PATTERN = Pattern.compile("auth_token=\"([^\"]+)\"");
    private static final Pattern RESOURCE_PATTERN = Pattern.compile("CHV\\.obj\\.resource=(\\{.+?\\});");

    private final String apiKey;
    private final String uploadUrl;
    private final String prewarmUrl;
    private final RestClient restClient;
    private final JsonMapper jsonMapper;
    private final AtomicLong lastPrewarmAt = new AtomicLong(0);

    public ImgBbClient(
            @Value("${app.imgbb.api-key:}") String apiKey,
            @Value("${app.imgbb.upload-url:https://api.imgbb.com/1/upload}") String uploadUrl,
            JsonMapper jsonMapper) {
        this.apiKey = apiKey;
        this.uploadUrl = uploadUrl;
        this.jsonMapper = jsonMapper;
        this.prewarmUrl = toOrigin(uploadUrl);

        System.setProperty("jdk.httpclient.keepalive.timeout", "300");
        System.setProperty("jdk.httpclient.keepalive.timeout.h2", "300");

        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(15));
        this.restClient = RestClient.builder().requestFactory(requestFactory).build();
    }

    public boolean isConfigured() {
        return apiKey != null && !apiKey.isBlank();
    }

    public UploadedImage upload(byte[] jpeg, String fileName) {
        if (!isConfigured()) {
            throw new ImgBbException("Chưa cấu hình IMGBB_API_KEY");
        }

        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("image", buildImagePart(jpeg, fileName));

        long uploadStartedAt = System.nanoTime();
        ImgBbUploadResponse response;
        try {
            response = requestUpload(form);
        } catch (ResourceAccessException firstFailure) {
            logger.warn("[ImgBB] Kết nối lỗi ở lần gửi đầu ({}), thử lại...", firstFailure.getMessage());
            try {
                response = requestUpload(form);
            } catch (RestClientException retryFailure) {
                logUploadFailure(retryFailure);
                throw new ImgBbException("Không tải được ảnh lên ImgBB", retryFailure);
            }
        } catch (RestClientException exception) {
            logUploadFailure(exception);
            throw new ImgBbException("Không tải được ảnh lên ImgBB", exception);
        }

        long uploadMillis = (System.nanoTime() - uploadStartedAt) / 1_000_000;
        String url = response == null || response.data() == null
                ? null
                : firstNonBlank(response.data().displayUrl(), response.data().url());
        if (response == null || !response.success() || url == null) {
            logger.error("[ImgBB] Phản hồi không hợp lệ: status={}, success={}",
                    response == null ? null : response.status(), response == null ? null : response.success());
            throw new ImgBbException("ImgBB trả về phản hồi không hợp lệ");
        }

        logger.info("[ImgBB] Đã tải ảnh {} lên sau {} ms", fileName, uploadMillis);
        return new UploadedImage(url, response.data().deleteUrl());
    }

    public void delete(String deleteUrl) {
        if (deleteUrl == null || deleteUrl.isBlank()) {
            return;
        }

        try {
            deleteOnImgBb(deleteUrl);
        } catch (ResourceAccessException firstFailure) {
            logger.warn("[ImgBB] Kết nối lỗi khi xoá ảnh ({}), thử lại...", maskToken(deleteUrl));
            try {
                deleteOnImgBb(deleteUrl);
            } catch (Exception retryFailure) {
                throw new ImgBbException("Không xoá được ảnh trên ImgBB", retryFailure);
            }
        } catch (Exception exception) {
            throw new ImgBbException("Không xoá được ảnh trên ImgBB", exception);
        }
    }

    public void prewarm() {
        long now = System.currentTimeMillis();
        long last = lastPrewarmAt.get();
        if (now - last < PREWARM_COOLDOWN_MILLIS || !lastPrewarmAt.compareAndSet(last, now)) {
            return;
        }

        if (!isConfigured()) {
            return;
        }

        try {
            restClient.get().uri(prewarmUrl).retrieve().toBodilessEntity();
            logger.debug("[ImgBB] Đã làm ấm kết nối");
        } catch (Exception exception) {
            logger.debug("[ImgBB] Không làm ấm được kết nối: {}", exception.getMessage());
        }
    }

    private void deleteOnImgBb(String deleteUrl) {
        ResponseEntity<String> page = restClient.get()
                .uri(deleteUrl)
                .header(HttpHeaders.USER_AGENT, BROWSER_USER_AGENT)
                .retrieve()
                .toEntity(String.class);

        String html = page.getBody() == null ? "" : page.getBody();
        Matcher tokenMatcher = AUTH_TOKEN_PATTERN.matcher(html);
        Matcher resourceMatcher = RESOURCE_PATTERN.matcher(html);
        if (!tokenMatcher.find() || !resourceMatcher.find()) {
            logger.warn("[ImgBB] Không đọc được thông tin xoá ảnh: {}", maskToken(deleteUrl));
            return;
        }

        ImgBbPageResource resource = jsonMapper.readValue(resourceMatcher.group(1), ImgBbPageResource.class);
        String owner = resource.user() == null ? "" : text(resource.user().id());

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("auth_token", tokenMatcher.group(1));
        form.add("action", "delete");
        form.add("delete", text(resource.type()));
        form.add("from", "resource");
        form.add("owner", owner);
        form.add("deleting[id]", text(resource.id()));
        form.add("deleting[type]", text(resource.type()));
        form.add("deleting[url]", text(resource.url()));
        form.add("deleting[privacy]", text(resource.privacy()));
        form.add("deleting[parent_url]", text(resource.parentUrl()));
        form.add("deleting[hash]", text(resource.hash()));

        String cookie = firstCookie(page.getHeaders());

        RestClient.RequestBodySpec request = restClient.post()
                .uri(IMGBB_DELETE_ENDPOINT)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .header(HttpHeaders.USER_AGENT, BROWSER_USER_AGENT)
                .header("X-Requested-With", "XMLHttpRequest")
                .header(HttpHeaders.REFERER, deleteUrl);
        if (cookie != null) {
            request = request.header(HttpHeaders.COOKIE, cookie);
        }

        String body = request.body(form).retrieve().body(String.class);
        if (body != null && body.contains("\"code\":200")) {
            logger.info("[ImgBB] Đã xoá ảnh: {}", resource.id());
        } else {
            logger.warn("[ImgBB] Chưa xác nhận xoá ảnh {} — phản hồi: {}", resource.id(), body);
        }
    }

    private ImgBbUploadResponse requestUpload(MultiValueMap<String, Object> form) {
        return restClient.post()
                .uri(uploadUrl + "?key={key}", apiKey)
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(form)
                .retrieve()
                .body(ImgBbUploadResponse.class);
    }

    private void logUploadFailure(RestClientException exception) {
        logger.error("[ImgBB] Gọi dịch vụ thất bại: {}", exception.getMessage());
        if (exception instanceof RestClientResponseException responseException) {
            logger.error("[ImgBB] Phản hồi: HTTP {} — {}",
                    responseException.getStatusCode().value(), responseException.getResponseBodyAsString());
        }
    }

    private String firstCookie(HttpHeaders headers) {
        List<String> cookies = headers.get(HttpHeaders.SET_COOKIE);
        if (cookies == null || cookies.isEmpty()) {
            return null;
        }
        String value = cookies.get(0);
        int separator = value.indexOf(';');
        return separator > 0 ? value.substring(0, separator) : value;
    }

    private String text(String value) {
        return value == null ? "" : value;
    }

    private HttpEntity<ByteArrayResource> buildImagePart(byte[] jpeg, String fileName) {
        ByteArrayResource image = new ByteArrayResource(jpeg) {
            @Override
            public String getFilename() {
                return fileName;
            }
        };

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.IMAGE_JPEG);
        return new HttpEntity<>(image, headers);
    }

    private static String toOrigin(String url) {
        try {
            URI uri = URI.create(url);
            return uri.getScheme() + "://" + uri.getAuthority() + "/";
        } catch (Exception exception) {
            return "https://api.imgbb.com/";
        }
    }

    public static String maskToken(String url) {
        int lastSlash = url.lastIndexOf('/');
        return lastSlash <= 0 ? "***" : url.substring(0, lastSlash + 1) + "***";
    }

    private String firstNonBlank(String first, String second) {
        if (first != null && !first.isBlank()) {
            return first;
        }
        if (second != null && !second.isBlank()) {
            return second;
        }
        return null;
    }

    public record UploadedImage(String url, String deleteUrl) {
    }

    public static class ImgBbException extends RuntimeException {

        public ImgBbException(String message) {
            super(message);
        }

        public ImgBbException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record ImgBbUploadResponse(boolean success, int status, ImgBbData data) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record ImgBbData(String id, String url, @JsonProperty("display_url") String displayUrl,
            @JsonProperty("delete_url") String deleteUrl) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record ImgBbPageResource(String id, String type, String url, String privacy,
            @JsonProperty("parent_url") String parentUrl, String hash, ImgBbPageUser user) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record ImgBbPageUser(String id) {
    }
}
