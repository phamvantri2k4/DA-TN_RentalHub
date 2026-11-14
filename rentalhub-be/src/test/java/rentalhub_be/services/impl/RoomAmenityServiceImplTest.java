package rentalhub_be.services.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import rentalhub_be.ai.index.AiSearchIndexPublisher;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.dto.rooms.RoomAmenitiesResponse;
import rentalhub_be.dto.rooms.UpdateRoomAmenitiesRequest;
import rentalhub_be.entities.Amenity;
import rentalhub_be.entities.RoomAmenity;
import rentalhub_be.repository.AmenityRepository;
import rentalhub_be.repository.RoomAmenityRepository;
import rentalhub_be.services.RoomService;

class RoomAmenityServiceImplTest {

    private RoomService roomService;
    private AmenityRepository amenityRepository;
    private RoomAmenityRepository roomAmenityRepository;
    private AiSearchIndexPublisher publisher;
    private RoomAmenityServiceImpl service;

    @BeforeEach
    void setUp() {
        roomService = mock(RoomService.class);
        amenityRepository = mock(AmenityRepository.class);
        roomAmenityRepository = mock(RoomAmenityRepository.class);
        publisher = mock(AiSearchIndexPublisher.class);
        service = new RoomAmenityServiceImpl(
                roomService, amenityRepository, roomAmenityRepository, publisher);

        when(amenityRepository.findByActiveTrueOrderByCategoryAscNameAsc())
                .thenReturn(List.of(amenity(2L, "AIR_CONDITIONER", "Máy lạnh"),
                        amenity(5L, "PARKING", "Chỗ để xe")));
    }

    @Test
    void getRoomAmenitiesMarksSelectedCodes() {
        when(roomAmenityRepository.findByRoomId(9L)).thenReturn(List.of(link(9L, 2L)));

        RoomAmenitiesResponse response = service.getRoomAmenities(1L, 9L);

        assertEquals(9L, response.roomId());
        assertTrue(option(response, "AIR_CONDITIONER").selected());
        assertFalse(option(response, "PARKING").selected());
    }

    @Test
    void updateReplacesSetDedupesAndPublishesReindex() {
        service.updateRoomAmenities(1L, 9L,
                new UpdateRoomAmenitiesRequest(List.of("air_conditioner", "PARKING", "AIR_CONDITIONER")));

        verify(roomService).getOwnedRoom(1L, 9L, "Bạn không có quyền cập nhật tiện ích phòng này.");
        verify(roomAmenityRepository).deleteByRoomId(9L);
        // "air_conditioner" và "AIR_CONDITIONER" trùng nhau sau khi chuẩn hoá → chỉ 2 liên kết.
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<RoomAmenity>> captor = ArgumentCaptor.forClass(List.class);
        verify(roomAmenityRepository).saveAll(captor.capture());
        assertEquals(2, captor.getValue().size());
        verify(publisher).roomChanged(9L);
    }

    @Test
    void updateRejectsUnknownAmenityCode() {
        AppException exception = assertThrows(AppException.class, () -> service.updateRoomAmenities(
                1L, 9L, new UpdateRoomAmenitiesRequest(List.of("AIR_CONDITIONER", "BALCONY"))));

        assertEquals("ROOM_AMENITY_NOT_FOUND", exception.getErrorCode());
        verify(roomAmenityRepository, never()).deleteByRoomId(anyLong());
        verify(publisher, never()).roomChanged(anyLong());
    }

    @Test
    void updateWithEmptyListClearsAmenities() {
        service.updateRoomAmenities(1L, 9L, new UpdateRoomAmenitiesRequest(List.of()));

        verify(roomAmenityRepository).deleteByRoomId(9L);
        verify(roomAmenityRepository, never()).saveAll(any());
        verify(publisher).roomChanged(9L);
    }

    private RoomAmenitiesResponse.AmenityOption option(RoomAmenitiesResponse response, String code) {
        return response.amenities().stream()
                .filter(item -> code.equals(item.code()))
                .findFirst()
                .orElseThrow();
    }

    private Amenity amenity(Long id, String code, String name) {
        Amenity amenity = new Amenity();
        amenity.setId(id);
        amenity.setCode(code);
        amenity.setName(name);
        amenity.setCategory("FACILITY");
        amenity.setActive(true);
        return amenity;
    }

    private RoomAmenity link(Long roomId, Long amenityId) {
        RoomAmenity link = new RoomAmenity();
        link.setRoomId(roomId);
        link.setAmenityId(amenityId);
        return link;
    }
}
