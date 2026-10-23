package rentalhub_be.services;

import java.util.List;
import org.springframework.web.multipart.MultipartFile;
import rentalhub_be.dto.rooms.ReorderRoomImagesRequest;
import rentalhub_be.dto.rooms.RoomImageResponse;

public interface RoomImageService {

    List<RoomImageResponse> getRoomImages(Long ownerId, Long roomId);

    List<RoomImageResponse> uploadRoomImages(Long ownerId, Long roomId, List<MultipartFile> files);

    void deleteRoomImage(Long ownerId, Long roomId, Long imageId);

    List<RoomImageResponse> reorderRoomImages(Long ownerId, Long roomId, ReorderRoomImagesRequest request);
}
