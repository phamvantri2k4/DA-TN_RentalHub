package rentalhub_be.services.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import rentalhub_be.common.constant.HostelStatus;
import rentalhub_be.common.constant.PostStatus;
import rentalhub_be.common.constant.RoomStatus;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.dto.posts.CreatePostRequest;
import rentalhub_be.dto.posts.PostResponse;
import rentalhub_be.entities.Hostel;
import rentalhub_be.entities.Post;
import rentalhub_be.entities.Room;
import rentalhub_be.entities.User;
import rentalhub_be.mapper.PostMapper;
import rentalhub_be.repository.PostRepository;
import rentalhub_be.services.RoomService;

class PostServiceImplTest {

    private static final Long OWNER_ID = 1L;
    private static final Long HOSTEL_ID = 5L;
    private static final Long ROOM_ID = 9L;
    private static final Long POST_ID = 31L;

    private PostRepository postRepository;
    private RoomService roomService;
    private PostMapper postMapper;
    private PostServiceImpl postService;
    private Room room;

    @BeforeEach
    void setUp() {
        postRepository = mock(PostRepository.class);
        roomService = mock(RoomService.class);
        postMapper = mock(PostMapper.class);
        postService = new PostServiceImpl(postRepository, roomService, postMapper);

        room = room(RoomStatus.AVAILABLE);
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), anyString())).thenReturn(room);
        when(postRepository.existsByRoom_IdAndStatusIn(ROOM_ID, PostStatus.ACTIVE_STATUSES))
                .thenReturn(false);
    }

    @Test
    void createPost_publishesListingForAvailableOwnedRoom() {
        CreatePostRequest request = new CreatePostRequest(
                ROOM_ID,
                " Phòng 101 giá tốt ",
                " Phòng thoáng mát, gần trung tâm ");
        PostResponse expected = postResponse();

        when(postRepository.saveAndFlush(any(Post.class))).thenAnswer(invocation -> {
            Post saved = invocation.getArgument(0);
            saved.setId(POST_ID);
            return saved;
        });
        when(postMapper.toResponse(any(Post.class))).thenReturn(expected);

        PostResponse result = postService.createPost(OWNER_ID, request);

        assertSame(expected, result);
        ArgumentCaptor<Post> captor = ArgumentCaptor.forClass(Post.class);
        verify(postRepository).saveAndFlush(captor.capture());
        Post saved = captor.getValue();
        assertSame(room, saved.getRoom());
        assertEquals("Phòng 101 giá tốt", saved.getTitle());
        assertEquals("Phòng thoáng mát, gần trung tâm", saved.getDescription());
        assertEquals(PostStatus.PUBLISHED, saved.getStatus());
        verify(postRepository).existsByRoom_IdAndStatusIn(ROOM_ID, PostStatus.ACTIVE_STATUSES);
    }

    @Test
    void createPost_rejectsRoomThatIsNotAvailable() {
        room.setStatus(RoomStatus.RENTED);
        CreatePostRequest request = request();

        AppException exception = assertThrows(AppException.class,
                () -> postService.createPost(OWNER_ID, request));

        assertEquals(ErrorCode.POST_ROOM_NOT_AVAILABLE, exception.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, exception.getHttpStatus());
        verify(postRepository, never()).existsByRoom_IdAndStatusIn(any(), any());
        verify(postRepository, never()).saveAndFlush(any(Post.class));
        verifyNoInteractions(postMapper);
    }

    @Test
    void createPost_rejectsRoomWithActiveListing() {
        CreatePostRequest request = request();
        when(postRepository.existsByRoom_IdAndStatusIn(ROOM_ID, PostStatus.ACTIVE_STATUSES))
                .thenReturn(true);

        AppException exception = assertThrows(AppException.class,
                () -> postService.createPost(OWNER_ID, request));

        assertEquals(ErrorCode.POST_ALREADY_EXISTS, exception.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, exception.getHttpStatus());
        verify(postRepository, never()).saveAndFlush(any(Post.class));
        verifyNoInteractions(postMapper);
    }

    @Test
    void createPost_mapsActiveListingConstraintViolationToConflict() {
        CreatePostRequest request = request();
        when(postRepository.saveAndFlush(any(Post.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate active post"));

        AppException exception = assertThrows(AppException.class,
                () -> postService.createPost(OWNER_ID, request));

        assertEquals(ErrorCode.POST_ALREADY_EXISTS, exception.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, exception.getHttpStatus());
        verifyNoInteractions(postMapper);
    }

    @Test
    void createPost_rejectsRoomOwnedByAnotherOwner() {
        CreatePostRequest request = request();
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), anyString()))
                .thenThrow(new AppException(ErrorCode.AUTH_FORBIDDEN,
                        "Bạn không có quyền đăng tin cho phòng này.", HttpStatus.FORBIDDEN));

        AppException exception = assertThrows(AppException.class,
                () -> postService.createPost(OWNER_ID, request));

        assertEquals(ErrorCode.AUTH_FORBIDDEN, exception.getErrorCode());
        assertEquals(HttpStatus.FORBIDDEN, exception.getHttpStatus());
        verifyNoInteractions(postRepository, postMapper);
    }

    @Test
    void createPost_rejectsUnknownRoom() {
        CreatePostRequest request = request();
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), anyString()))
                .thenThrow(new AppException(ErrorCode.ROOM_NOT_FOUND,
                        "Không tìm thấy phòng.", HttpStatus.NOT_FOUND));

        AppException exception = assertThrows(AppException.class,
                () -> postService.createPost(OWNER_ID, request));

        assertEquals(ErrorCode.ROOM_NOT_FOUND, exception.getErrorCode());
        assertEquals(HttpStatus.NOT_FOUND, exception.getHttpStatus());
        verifyNoInteractions(postRepository, postMapper);
    }

    @Test
    void getActiveRoomIds_returnsRoomsWithActiveListingsInOwnedHostel() {
        List<Long> expected = List.of(ROOM_ID, 12L);
        when(roomService.getMyHostelRooms(OWNER_ID, HOSTEL_ID)).thenReturn(List.of());
        when(postRepository.findRoomIdsByHostelIdAndStatusIn(HOSTEL_ID,
                PostStatus.ACTIVE_STATUSES)).thenReturn(expected);

        List<Long> result = postService.getActiveRoomIds(OWNER_ID, HOSTEL_ID);

        assertEquals(expected, result);
        verify(roomService).getMyHostelRooms(OWNER_ID, HOSTEL_ID);
        verify(postRepository).findRoomIdsByHostelIdAndStatusIn(HOSTEL_ID,
                PostStatus.ACTIVE_STATUSES);
    }

    @Test
    void getActiveRoomIds_returnsEmptyListWhenNoRoomHasActiveListing() {
        when(roomService.getMyHostelRooms(OWNER_ID, HOSTEL_ID)).thenReturn(List.of());
        when(postRepository.findRoomIdsByHostelIdAndStatusIn(HOSTEL_ID,
                PostStatus.ACTIVE_STATUSES)).thenReturn(List.of());

        List<Long> result = postService.getActiveRoomIds(OWNER_ID, HOSTEL_ID);

        assertEquals(List.of(), result);
    }

    @Test
    void getActiveRoomIds_rejectsHostelOwnedByAnotherOwner() {
        when(roomService.getMyHostelRooms(OWNER_ID, HOSTEL_ID))
                .thenThrow(new AppException(ErrorCode.AUTH_FORBIDDEN,
                        "Bạn không có quyền xem phòng của nhà trọ này.", HttpStatus.FORBIDDEN));

        AppException exception = assertThrows(AppException.class,
                () -> postService.getActiveRoomIds(OWNER_ID, HOSTEL_ID));

        assertEquals(ErrorCode.AUTH_FORBIDDEN, exception.getErrorCode());
        assertEquals(HttpStatus.FORBIDDEN, exception.getHttpStatus());
        verifyNoInteractions(postRepository);
    }

    private CreatePostRequest request() {
        return new CreatePostRequest(ROOM_ID, "Phòng 101 giá tốt", "Phòng thoáng mát");
    }

    private PostResponse postResponse() {
        return new PostResponse(
                POST_ID,
                ROOM_ID,
                HOSTEL_ID,
                "Nhà trọ An",
                "Phòng 101",
                "Phòng 101 giá tốt",
                "Phòng thoáng mát, gần trung tâm",
                PostStatus.PUBLISHED,
                LocalDateTime.now(),
                null);
    }

    private Room room(String status) {
        User owner = new User();
        owner.setId(OWNER_ID);
        owner.setFullName("Nguyễn Văn Chủ");
        owner.setEmail("owner@example.com");

        Hostel hostel = new Hostel();
        hostel.setId(HOSTEL_ID);
        hostel.setOwner(owner);
        hostel.setName("Nhà trọ An");
        hostel.setAddress("1 Lê Lợi");
        hostel.setProvince("TP. Hồ Chí Minh");
        hostel.setStatus(HostelStatus.ACTIVE);

        Room result = new Room();
        result.setId(ROOM_ID);
        result.setHostel(hostel);
        result.setName("Phòng 101");
        result.setDescription("Phòng thoáng mát");
        result.setPrice(new BigDecimal("2000000"));
        result.setDeposit(new BigDecimal("1000000"));
        result.setArea(new BigDecimal("18.5"));
        result.setStatus(status);
        result.setCreatedAt(LocalDateTime.now());
        return result;
    }
}
