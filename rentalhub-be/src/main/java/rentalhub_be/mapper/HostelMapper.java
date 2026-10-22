package rentalhub_be.mapper;

import org.springframework.stereotype.Component;
import rentalhub_be.dto.hostels.HostelResponse;
import rentalhub_be.entities.Hostel;

@Component
public class HostelMapper {

    public HostelResponse toResponse(Hostel hostel, long roomCount) {
        return new HostelResponse(
                hostel.getId(),
                hostel.getOwner().getId(),
                hostel.getName(),
                hostel.getAddress(),
                hostel.getWard(),
                hostel.getProvince(),
                hostel.getLatitude(),
                hostel.getLongitude(),
                hostel.getDescription(),
                hostel.getStatus(),
                hostel.getCreatedAt(),
                hostel.getUpdatedAt(),
                roomCount);
    }
}
