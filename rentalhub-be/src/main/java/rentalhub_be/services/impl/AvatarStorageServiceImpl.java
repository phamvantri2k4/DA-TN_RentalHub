package rentalhub_be.services.impl;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.multipart.MultipartFile;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.services.AvatarStorageService;
import tools.jackson.databind.json.JsonMapper;

@Service
public class AvatarStorageServiceImpl implements AvatarStorageService {

    private static final Logger logger = LoggerFactory.getLogger(AvatarStorageServiceImpl.class);

    private static final long MAX_FILE_BYTES = 32L * 1024 * 1024;
    private static final int AVATAR_SIZE = 512;
    private static final float JPEG_QUALITY = 0.85f;
    private static final long PREWARM_COOLDOWN_MILLIS = 10_000L;
    private static final long MAX_IMAGE_PIXELS = 200_000_000L;
    private static final long SAFE_DECODE_PIXELS = 16_000_000L;
    private static final Set<String> SUPPORTED_CONTENT_TYPES = Set.of("image/jpeg", "image/jpg", "image/png");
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

    public AvatarStorageServiceImpl(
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

    @Override
    public AvatarUploadResult uploadAvatar(Long userId, MultipartFile file) {
        byte[] jpeg = normalizeToJpeg(file);

        if (apiKey == null || apiKey.isBlank()) {
            logger.error("[Avatar] Chưa cấu hình IMGBB_API_KEY trong .env — không thể tải ảnh lên ImgBB");
            throw new AppException(ErrorCode.AVATAR_STORAGE_UNAVAILABLE,
                    "Dịch vụ lưu ảnh chưa được cấu hình. Vui lòng thử lại sau.", HttpStatus.SERVICE_UNAVAILABLE);
        }

        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("image", buildImagePart(userId, jpeg));

        long uploadStartedAt = System.nanoTime();
        ImgBbUploadResponse response;
        try {
            response = requestImgBbUpload(form);
        } catch (ResourceAccessException firstFailure) {
            logger.warn("[Avatar] Kết nối ImgBB lỗi ở lần gửi đầu ({}), thử lại...", firstFailure.getMessage());
            try {
                response = requestImgBbUpload(form);
            } catch (RestClientException retryFailure) {
                logUploadFailure(retryFailure);
                throw storageFailed();
            }
        } catch (RestClientException exception) {
            logUploadFailure(exception);
            throw storageFailed();
        }

        long uploadMillis = (System.nanoTime() - uploadStartedAt) / 1_000_000;
        String url = response == null || response.data() == null
                ? null
                : firstNonBlank(response.data().displayUrl(), response.data().url());
        if (response == null || !response.success() || url == null) {
            logger.error("[Avatar] ImgBB trả về phản hồi không hợp lệ: status={}, success={}",
                    response == null ? null : response.status(), response == null ? null : response.success());
            throw storageFailed();
        }

        String deleteUrl = response.data().deleteUrl();
        logger.info("[Avatar] Đã tải ảnh đại diện của user {} lên ImgBB sau {} ms: {}", userId, uploadMillis, url);
        return new AvatarUploadResult(url, deleteUrl);
    }

    @Override
    @Async
    public void deleteAvatar(String deleteUrl) {
        if (deleteUrl == null || deleteUrl.isBlank()) {
            return;
        }

        try {
            deleteOnImgBb(deleteUrl);
        } catch (ResourceAccessException firstFailure) {
            logger.warn("[Avatar] Kết nối ImgBB lỗi khi xoá ảnh ({}), thử lại...", maskToken(deleteUrl));
            try {
                deleteOnImgBb(deleteUrl);
            } catch (Exception retryFailure) {
                logger.warn("[Avatar] Không xoá được ảnh cũ trên ImgBB ({}): {}", maskToken(deleteUrl),
                        retryFailure.getMessage());
            }
        } catch (Exception exception) {
            logger.warn("[Avatar] Không xoá được ảnh cũ trên ImgBB ({}): {}", maskToken(deleteUrl),
                    exception.getMessage());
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
            logger.warn("[Avatar] Không đọc được thông tin xoá ảnh từ ImgBB: {}", maskToken(deleteUrl));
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
            logger.info("[Avatar] Đã xoá ảnh cũ trên ImgBB: {}", resource.id());
        } else {
            logger.warn("[Avatar] ImgBB chưa xác nhận xoá ảnh {} — phản hồi: {}", resource.id(), body);
        }
    }

    private ImgBbUploadResponse requestImgBbUpload(MultiValueMap<String, Object> form) {
        return restClient.post()
                .uri(uploadUrl + "?key={key}", apiKey)
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(form)
                .retrieve()
                .body(ImgBbUploadResponse.class);
    }

    private void logUploadFailure(RestClientException exception) {
        logger.error("[Avatar] Gọi ImgBB thất bại: {}", exception.getMessage());
        if (exception instanceof RestClientResponseException responseException) {
            logger.error("[Avatar] ImgBB trả về: HTTP {} — {}",
                    responseException.getStatusCode().value(), responseException.getResponseBodyAsString());
        }
    }

    @Override
    @Async
    public void prewarm() {
        long now = System.currentTimeMillis();
        long last = lastPrewarmAt.get();
        if (now - last < PREWARM_COOLDOWN_MILLIS || !lastPrewarmAt.compareAndSet(last, now)) {
            return;
        }

        if (apiKey == null || apiKey.isBlank()) {
            return;
        }

        try {
            restClient.get().uri(prewarmUrl).retrieve().toBodilessEntity();
            logger.debug("[Avatar] Đã làm ấm kết nối tới ImgBB");
        } catch (Exception exception) {
            logger.debug("[Avatar] Không làm ấm được kết nối ImgBB: {}", exception.getMessage());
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

    private HttpEntity<ByteArrayResource> buildImagePart(Long userId, byte[] jpeg) {
        ByteArrayResource image = new ByteArrayResource(jpeg) {
            @Override
            public String getFilename() {
                return "avatar-" + userId + ".jpg";
            }
        };

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.IMAGE_JPEG);
        return new HttpEntity<>(image, headers);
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
        try (ImageInputStream input = ImageIO.createImageInputStream(file.getInputStream())) {
            if (input == null) {
                throw invalidImage();
            }

            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw invalidImage();
            }

            ImageReader reader = readers.next();
            try {
                reader.setInput(input);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width <= 0 || height <= 0) {
                    throw invalidImage();
                }

                long pixels = (long) width * height;
                if (pixels > MAX_IMAGE_PIXELS) {
                    throw new AppException(ErrorCode.AVATAR_IMAGE_INVALID,
                            "Ảnh có kích thước quá lớn để xử lý. Vui lòng chọn ảnh khác", HttpStatus.BAD_REQUEST);
                }

                ImageReadParam readParam = reader.getDefaultReadParam();
                if (pixels > SAFE_DECODE_PIXELS) {
                    int factor = (int) Math.ceil(Math.sqrt((double) pixels / SAFE_DECODE_PIXELS));
                    readParam.setSourceSubsampling(factor, factor, 0, 0);
                }

                BufferedImage image = reader.read(0, readParam);
                if (image == null) {
                    throw invalidImage();
                }
                return image;
            } finally {
                reader.dispose();
            }
        } catch (IOException exception) {
            logger.warn("[Avatar] Không đọc được tệp ảnh tải lên: {}", exception.getMessage());
            throw invalidImage();
        }
    }

    private AppException invalidImage() {
        return new AppException(ErrorCode.AVATAR_IMAGE_INVALID,
                "Tệp đã chọn không phải ảnh hợp lệ", HttpStatus.BAD_REQUEST);
    }

    private byte[] encodeJpeg(BufferedImage image) {
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpeg");
        if (!writers.hasNext()) {
            logger.error("[Avatar] Môi trường JDK không có bộ mã hoá JPEG");
            throw storageFailed();
        }

        ImageWriter writer = writers.next();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (ImageOutputStream imageOutput = ImageIO.createImageOutputStream(output)) {
            writer.setOutput(imageOutput);
            ImageWriteParam params = writer.getDefaultWriteParam();
            if (params.canWriteCompressed()) {
                params.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                params.setCompressionQuality(JPEG_QUALITY);
            }
            writer.write(null, new IIOImage(image, null, null), params);
            return output.toByteArray();
        } catch (IOException exception) {
            logger.error("[Avatar] Không mã hoá được ảnh JPEG: {}", exception.getMessage());
            throw storageFailed();
        } finally {
            writer.dispose();
        }
    }

    private AppException storageFailed() {
        return new AppException(ErrorCode.AVATAR_STORAGE_FAILED,
                "Không tải được ảnh lên. Vui lòng thử lại sau", HttpStatus.BAD_GATEWAY);
    }

    private static String toOrigin(String url) {
        try {
            URI uri = URI.create(url);
            return uri.getScheme() + "://" + uri.getAuthority() + "/";
        } catch (Exception exception) {
            return "https://api.imgbb.com/";
        }
    }

    private static String maskToken(String url) {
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
