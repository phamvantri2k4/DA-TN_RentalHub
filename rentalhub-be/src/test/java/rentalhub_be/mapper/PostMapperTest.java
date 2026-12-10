package rentalhub_be.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import rentalhub_be.common.constant.HostelStatus;
import rentalhub_be.common.constant.PostStatus;
import rentalhub_be.common.constant.RoomStatus;
import rentalhub_be.dto.posts.PostDetailResponse;
import rentalhub_be.dto.posts.PostFeedResponse;
import rentalhub_be.dto.posts.PostResponse;
import rentalhub_be.dto.posts.RoomListingManagementResponse;
import rentalhub_be.dto.rooms.RoomImageResponse;
import rentalhub_be.entities.Hostel;
import rentalhub_be.entities.Post;
import rentalhub_be.entities.Room;

class PostMapperTest {

    private static final Long POST_ID = 31L;
    private static final Long ROOM_ID = 9L;
    private static final Long HOSTEL_ID = 5L;

    private final PostMapper postMapper = new PostMapper();

    @Test
    void toResponse_mapsListingSummaryAndHostel() {
        Post post = post();

        PostResponse result = postMapper.toResponse(post);

        assertEquals(POST_ID, result.id());
        assertEquals(ROOM_ID, result.roomId());
        assertEquals(HOSTEL_ID, result.hostelId());
        assertEquals("Nhà trọ An", result.hostelName());
        assertEquals("Phòng 101", result.roomName());
        assertEquals("Phòng 101 giá tốt", result.title());
        assertEquals("Phòng thoáng mát, gần trung tâm", result.description());
        assertEquals(PostStatus.PUBLISHED, result.status());
        assertEquals(post.getCreatedAt(), result.createdAt());
        assertEquals(post.getUpdatedAt(), result.updatedAt());
    }

    @Test
    void toFeedResponse_mapsListingRoomHostelAndCoverImage() {
        Post post = post();

        PostFeedResponse result = postMapper.toFeedResponse(post, "https://example.com/cover.jpg");

        assertEquals(POST_ID, result.id());
        assertEquals(ROOM_ID, result.roomId());
        assertEquals(HOSTEL_ID, result.hostelId());
        assertEquals("Nhà trọ An", result.hostelName());
        assertEquals("1 Lê Lợi", result.hostelAddress());
        assertEquals("Phường Bến Nghé", result.hostelWard());
        assertEquals("TP. Hồ Chí Minh", result.hostelProvince());
        assertEquals(new BigDecimal("10.7769"), result.hostelLatitude());
        assertEquals(new BigDecimal("106.7009"), result.hostelLongitude());
        assertEquals("Phòng 101", result.roomName());
        assertEquals(new BigDecimal("2000000"), result.price());
        assertEquals(new BigDecimal("1000000"), result.deposit());
        assertEquals(new BigDecimal("18.5"), result.area());
        assertEquals("Phòng 101 giá tốt", result.title());
        assertEquals("Phòng thoáng mát, gần trung tâm", result.description());
        assertEquals("https://example.com/cover.jpg", result.coverImageUrl());
        assertEquals(post.getCreatedAt(), result.createdAt());
        assertEquals(post.getUpdatedAt(), result.updatedAt());
    }

    @Test
    void toRoomListingManagement_mapsRoomAndCurrentListing() {
        Post post = post();

        RoomListingManagementResponse result = postMapper.toRoomListingManagement(
                post.getRoom(), post, "https://example.com/cover.jpg");

        assertEquals(ROOM_ID, result.roomId());
        assertEquals("Phòng 101", result.roomName());
        assertEquals(RoomStatus.AVAILABLE, result.roomStatus());
        assertEquals(new BigDecimal("2000000"), result.price());
        assertEquals(new BigDecimal("1000000"), result.deposit());
        assertEquals(new BigDecimal("18.5"), result.area());
        assertEquals(HOSTEL_ID, result.hostelId());
        assertEquals("Nhà trọ An", result.hostelName());
        assertNotNull(result.listing());
        assertEquals(POST_ID, result.listing().id());
        assertEquals("Phòng 101 giá tốt", result.listing().title());
        assertEquals(PostStatus.PUBLISHED, result.listing().status());
        assertEquals("https://example.com/cover.jpg", result.listing().coverImageUrl());
        assertEquals(post.getUpdatedAt(), result.listing().updatedAt());
    }

    @Test
    void toRoomListingManagement_returnsNullListingWhenRoomHasNoPost() {
        Post post = post();

        RoomListingManagementResponse result = postMapper.toRoomListingManagement(
                post.getRoom(), null, null);

        assertEquals(ROOM_ID, result.roomId());
        assertEquals("Nhà trọ An", result.hostelName());
        assertNull(result.listing());
    }

    @Test
    void toDetailResponse_mapsPostRoomHostelAndImages() {
        Post post = post();
        List<RoomImageResponse> images = List.of(
                new RoomImageResponse(1L, ROOM_ID, "https://example.com/1.jpg", 0,
                        LocalDateTime.of(2026, 10, 1, 8, 30)),
                new RoomImageResponse(2L, ROOM_ID, "https://example.com/2.jpg", 1,
                        LocalDateTime.of(2026, 10, 1, 8, 31)));

        PostDetailResponse result = postMapper.toDetailResponse(post, images);

        assertEquals(POST_ID, result.id());
        assertEquals(ROOM_ID, result.roomId());
        assertEquals(HOSTEL_ID, result.hostelId());
        assertEquals("Nhà trọ An", result.hostelName());
        assertEquals("1 Lê Lợi", result.hostelAddress());
        assertEquals("Phường Bến Nghé", result.hostelWard());
        assertEquals("TP. Hồ Chí Minh", result.hostelProvince());
        assertEquals(new BigDecimal("10.7769"), result.hostelLatitude());
        assertEquals(new BigDecimal("106.7009"), result.hostelLongitude());
        assertEquals("Phòng 101", result.roomName());
        assertEquals(new BigDecimal("2000000"), result.price());
        assertEquals(new BigDecimal("1000000"), result.deposit());
        assertEquals(new BigDecimal("18.5"), result.area());
        assertEquals(RoomStatus.AVAILABLE, result.roomStatus());
        assertEquals("Phòng 101 giá tốt", result.title());
        assertEquals("Phòng thoáng mát, gần trung tâm", result.description());
        assertEquals(PostStatus.PUBLISHED, result.status());
        assertEquals(images, result.images());
        assertEquals(post.getCreatedAt(), result.createdAt());
        assertEquals(post.getUpdatedAt(), result.updatedAt());
    }

    private Post post() {
        Hostel hostel = new Hostel();
        hostel.setId(HOSTEL_ID);
        hostel.setName("Nhà trọ An");
        hostel.setAddress("1 Lê Lợi");
        hostel.setWard("Phường Bến Nghé");
        hostel.setProvince("TP. Hồ Chí Minh");
        hostel.setLatitude(new BigDecimal("10.7769"));
        hostel.setLongitude(new BigDecimal("106.7009"));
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

        LocalDateTime createdAt = LocalDateTime.of(2026, 9, 20, 10, 15);
        LocalDateTime updatedAt = LocalDateTime.of(2026, 10, 2, 9, 45);

        Post post = new Post();
        post.setId(POST_ID);
        post.setRoom(room);
        post.setTitle("Phòng 101 giá tốt");
        post.setDescription("Phòng thoáng mát, gần trung tâm");
        post.setStatus(PostStatus.PUBLISHED);
        post.setCreatedAt(createdAt);
        post.setUpdatedAt(updatedAt);
        return post;
    }
}
