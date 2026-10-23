package rentalhub_be.mapper;

import org.springframework.stereotype.Component;
import rentalhub_be.dto.rooms.RoomImageResponse;
import rentalhub_be.entities.RoomImage;

@Component
public class RoomImageMapper {

    public RoomImageResponse toResponse(RoomImage image) {
        return new RoomImageResponse(
                image.getId(),
                image.getRoom().getId(),
                image.getImageUrl(),
                image.getSortOrder(),
                image.getCreatedAt());
    }
}
