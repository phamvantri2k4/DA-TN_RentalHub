package rentalhub_be.services;

import org.springframework.web.multipart.MultipartFile;

public interface AvatarStorageService {

    AvatarUploadResult uploadAvatar(Long userId, MultipartFile file);

    void deleteAvatar(String deleteUrl);

    void prewarm();

    record AvatarUploadResult(String url, String deleteUrl) {
    }
}
