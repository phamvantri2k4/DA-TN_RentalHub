package rentalhub_be.services;

import org.springframework.web.multipart.MultipartFile;

public interface RoomImageStorageService {

    StoredImage upload(Long roomId, MultipartFile file);

    void delete(String deleteUrl);

    record StoredImage(String url, String deleteUrl) {
    }
}
