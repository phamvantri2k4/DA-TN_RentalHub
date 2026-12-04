package rentalhub_be.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import rentalhub_be.common.constant.HostelStatus;
import rentalhub_be.common.constant.RoomStatus;
import rentalhub_be.dto.rooms.RoomSearchResponse;
import rentalhub_be.entities.Hostel;
import rentalhub_be.entities.Room;
import rentalhub_be.entities.User;

class RoomMapperTest {

    private static final Long ROOM_ID = 9L;
    private static final Long HOSTEL_ID = 5L;
    private static final Long OWNER_ID = 7L;

    private final RoomMapper roomMapper = new RoomMapper();

    @Test
    void toSearchResponse_mapsRoomAndHostelLocation() {
        Room room = room();

        RoomSearchResponse result = roomMapper.toSearchResponse(room);

        assertEquals(ROOM_ID, result.id());
        assertEquals(HOSTEL_ID, result.hostelId());
        assertEquals("Nhà trọ An", result.hostelName());
        assertEquals("1 Lê Lợi", result.hostelAddress());
        assertEquals("Phường Bến Nghé", result.hostelWard());
        assertEquals("TP. Hồ Chí Minh", result.hostelProvince());
        assertEquals(new BigDecimal("10.7769"), result.hostelLatitude());
        assertEquals(new BigDecimal("106.7009"), result.hostelLongitude());
        assertEquals(OWNER_ID, result.ownerId());
        assertEquals("Phòng 101", result.name());
        assertEquals("Phòng thoáng mát", result.description());
        assertEquals(new BigDecimal("2000000"), result.price());
        assertEquals(new BigDecimal("1000000"), result.deposit());
        assertEquals(new BigDecimal("18.5"), result.area());
        assertEquals(RoomStatus.AVAILABLE, result.status());
        assertEquals(room.getCreatedAt(), result.createdAt());
        assertEquals(room.getUpdatedAt(), result.updatedAt());
    }

    private Room room() {
        User owner = new User();
        owner.setId(OWNER_ID);
        owner.setFullName("Chủ trọ An");

        Hostel hostel = new Hostel();
        hostel.setId(HOSTEL_ID);
        hostel.setName("Nhà trọ An");
        hostel.setAddress("1 Lê Lợi");
        hostel.setWard("Phường Bến Nghé");
        hostel.setProvince("TP. Hồ Chí Minh");
        hostel.setLatitude(new BigDecimal("10.7769"));
        hostel.setLongitude(new BigDecimal("106.7009"));
        hostel.setOwner(owner);
        hostel.setStatus(HostelStatus.ACTIVE);

        Room room = new Room();
        room.setId(ROOM_ID);
        room.setHostel(hostel);
        room.setName("Phòng 101");
        room.setDescription("Phòng thoáng mát");
        room.setPrice(new BigDecimal("2000000"));
        room.setDeposit(new BigDecimal("1000000"));
        room.setArea(new BigDecimal("18.5"));
        room.setStatus(RoomStatus.AVAILABLE);
        room.setCreatedAt(LocalDateTime.of(2026, 9, 20, 10, 15));
        room.setUpdatedAt(LocalDateTime.of(2026, 10, 2, 9, 45));
        return room;
    }
}
