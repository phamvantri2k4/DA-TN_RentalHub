package rentalhub_be.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import rentalhub_be.common.constant.RentalRequestStatus;
import rentalhub_be.common.constant.RentalRequestType;
import rentalhub_be.common.constant.RoomStatus;
import rentalhub_be.dto.rentalrequests.RentalRequestResponse;
import rentalhub_be.entities.Hostel;
import rentalhub_be.entities.RentalRequest;
import rentalhub_be.entities.Room;
import rentalhub_be.entities.User;

class RentalRequestMapperTest {

    private static final Long REQUEST_ID = 11L;
    private static final Long ROOM_ID = 9L;
    private static final Long RENTER_ID = 3L;

    private final RentalRequestMapper rentalRequestMapper = new RentalRequestMapper();

    @Test
    void toResponse_mapsRequestRoomHostelAndRenter() {
        LocalDateTime sentAt = LocalDateTime.of(2026, 10, 31, 9, 0);
        RentalRequest rentalRequest = new RentalRequest();
        rentalRequest.setId(REQUEST_ID);
        rentalRequest.setRoom(room());
        rentalRequest.setRenter(renter());
        rentalRequest.setRequestType(RentalRequestType.RENT);
        rentalRequest.setStatus(RentalRequestStatus.PENDING);
        rentalRequest.setNote("Muốn thuê");
        rentalRequest.setSentAt(sentAt);

        RentalRequestResponse result = rentalRequestMapper.toResponse(rentalRequest);

        assertEquals(REQUEST_ID, result.id());
        assertEquals(ROOM_ID, result.roomId());
        assertEquals("Phòng 101", result.roomName());
        assertEquals("Nhà trọ An", result.hostelName());
        assertEquals(5L, result.hostelId());
        assertEquals(RENTER_ID, result.renterId());
        assertEquals("Nguyễn Văn An", result.renterName());
        assertEquals(RentalRequestType.RENT, result.requestType());
        assertEquals(RentalRequestStatus.PENDING, result.status());
        assertEquals(RoomStatus.AVAILABLE, result.roomStatus());
        assertEquals("Muốn thuê", result.note());
        assertEquals(sentAt, result.sentAt());
        assertNull(result.updatedAt());
    }

    private Room room() {
        Hostel hostel = new Hostel();
        hostel.setId(5L);
        hostel.setName("Nhà trọ An");

        Room room = new Room();
        room.setId(ROOM_ID);
        room.setName("Phòng 101");
        room.setHostel(hostel);
        room.setStatus(RoomStatus.AVAILABLE);
        return room;
    }

    private User renter() {
        User renter = new User();
        renter.setId(RENTER_ID);
        renter.setFullName("Nguyễn Văn An");
        return renter;
    }
}
