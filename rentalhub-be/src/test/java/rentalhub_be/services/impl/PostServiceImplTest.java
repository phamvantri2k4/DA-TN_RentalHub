package rentalhub_be.services.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import rentalhub_be.common.constant.HostelStatus;
import rentalhub_be.common.constant.PostStatus;
import rentalhub_be.common.constant.RoomStatus;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.common.util.PageRequestUtils;
import rentalhub_be.dto.posts.AdminPostStatusRequest;
import rentalhub_be.dto.posts.CreatePostRequest;
import rentalhub_be.dto.posts.PostDetailResponse;
import rentalhub_be.dto.posts.PostFeedResponse;
import rentalhub_be.dto.posts.PostResponse;
import rentalhub_be.dto.posts.RoomListingManagementResponse;
import rentalhub_be.dto.posts.UpdatePostRequest;
import rentalhub_be.dto.posts.UpdatePostStatusRequest;
import rentalhub_be.dto.rooms.RoomImageResponse;
import rentalhub_be.entities.Hostel;
import rentalhub_be.entities.Post;
import rentalhub_be.entities.Room;
import rentalhub_be.entities.RoomImage;
import rentalhub_be.entities.User;
import rentalhub_be.mapper.PostMapper;
import rentalhub_be.repository.PostRepository;
import rentalhub_be.repository.RoomImageRepository;
import rentalhub_be.repository.RoomRepository;
import rentalhub_be.services.RoomImageService;
import rentalhub_be.services.RoomService;

class PostServiceImplTest {

    private static final Long OWNER_ID = 1L;
    private static final Long HOSTEL_ID = 5L;
    private static final Long ROOM_ID = 9L;
    private static final Long POST_ID = 31L;

    private PostRepository postRepository;
    private RoomService roomService;
    private RoomImageService roomImageService;
    private RoomImageRepository roomImageRepository;
    private RoomRepository roomRepository;
    private PostMapper postMapper;
    private rentalhub_be.ai.index.AiSearchIndexPublisher aiSearchIndexPublisher;
    private PostServiceImpl postService;
    private Room room;

    @BeforeEach
    void setUp() {
        postRepository = mock(PostRepository.class);
        roomService = mock(RoomService.class);
        roomImageService = mock(RoomImageService.class);
        roomImageRepository = mock(RoomImageRepository.class);
        roomRepository = mock(RoomRepository.class);
        postMapper = mock(PostMapper.class);
        aiSearchIndexPublisher = mock(rentalhub_be.ai.index.AiSearchIndexPublisher.class);
        postService = new PostServiceImpl(postRepository, roomService, roomImageService,
                roomImageRepository, roomRepository, postMapper,
                aiSearchIndexPublisher);

        room = room(RoomStatus.AVAILABLE);
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), anyString())).thenReturn(room);
        when(postRepository.existsByRoom_IdAndStatusIn(ROOM_ID, PostStatus.ACTIVE_STATUSES))
                .thenReturn(false);
    }

    @Test
    void createPost_submitsListingForAdminReview() {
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
        // Tạo tin không được công khai ngay mà phải chờ Admin duyệt.
        assertEquals(PostStatus.PENDING_REVIEW, saved.getStatus());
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
    void updatePost_updatesTitleDescriptionAndTimestampWithoutChangingStatus() {
        Post post = post();
        post.setStatus(PostStatus.RENTED);
        PostResponse expected = postResponse();
        UpdatePostRequest request = new UpdatePostRequest(
                " Tiêu đề mới ",
                " Mô tả mới cho tin đăng ");
        when(postRepository.findById(POST_ID)).thenReturn(Optional.of(post));
        when(postRepository.saveAndFlush(post)).thenReturn(post);
        when(postMapper.toResponse(post)).thenReturn(expected);

        PostResponse result = postService.updatePost(OWNER_ID, POST_ID, request);

        assertSame(expected, result);
        assertEquals("Tiêu đề mới", post.getTitle());
        assertEquals("Mô tả mới cho tin đăng", post.getDescription());
        assertEquals(PostStatus.RENTED, post.getStatus());
        assertNotNull(post.getUpdatedAt());
        verify(roomService).getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), anyString());
        verify(postRepository).saveAndFlush(post);
        verify(postMapper).toResponse(post);
    }

    @Test
    void updatePost_sendsPublishedListingBackForReview() {
        Post post = post();
        post.setStatus(PostStatus.PUBLISHED);
        when(postRepository.findById(POST_ID)).thenReturn(Optional.of(post));
        when(postRepository.saveAndFlush(post)).thenReturn(post);
        when(postMapper.toResponse(post)).thenReturn(postResponse());

        postService.updatePost(OWNER_ID, POST_ID,
                new UpdatePostRequest("Tiêu đề mới", "Mô tả mới cho tin đăng"));

        // Sửa nội dung tin đã công khai → rời sàn và chờ Admin duyệt lại.
        assertEquals(PostStatus.PENDING_REVIEW, post.getStatus());
        verify(postRepository).saveAndFlush(post);
        verify(aiSearchIndexPublisher).postChanged(POST_ID);
    }

    @Test
    void updatePost_sendsHiddenListingBackForReview() {
        Post post = post();
        post.setStatus(PostStatus.HIDDEN);
        when(postRepository.findById(POST_ID)).thenReturn(Optional.of(post));
        when(postRepository.saveAndFlush(post)).thenReturn(post);
        when(postMapper.toResponse(post)).thenReturn(postResponse());

        postService.updatePost(OWNER_ID, POST_ID,
                new UpdatePostRequest("Tiêu đề mới", "Mô tả mới cho tin đăng"));

        assertEquals(PostStatus.PENDING_REVIEW, post.getStatus());
    }

    @Test
    void updatePost_sendsRejectedListingBackForReview() {
        Post post = post();
        post.setStatus(PostStatus.REJECTED);
        when(postRepository.findById(POST_ID)).thenReturn(Optional.of(post));
        when(postRepository.saveAndFlush(post)).thenReturn(post);
        when(postMapper.toResponse(post)).thenReturn(postResponse());

        postService.updatePost(OWNER_ID, POST_ID,
                new UpdatePostRequest("Tiêu đề mới", "Mô tả mới cho tin đăng"));

        // Chủ trọ sửa tin bị từ chối → gửi lại để Admin duyệt.
        assertEquals(PostStatus.PENDING_REVIEW, post.getStatus());
    }

    @Test
    void updatePost_keepsPendingListingInReview() {
        Post post = post();
        post.setStatus(PostStatus.PENDING_REVIEW);
        when(postRepository.findById(POST_ID)).thenReturn(Optional.of(post));
        when(postRepository.saveAndFlush(post)).thenReturn(post);
        when(postMapper.toResponse(post)).thenReturn(postResponse());

        postService.updatePost(OWNER_ID, POST_ID,
                new UpdatePostRequest("Tiêu đề mới", "Mô tả mới cho tin đăng"));

        assertEquals(PostStatus.PENDING_REVIEW, post.getStatus());
    }

    @Test
    void updatePost_rejectsUnknownPost() {
        when(postRepository.findById(POST_ID)).thenReturn(Optional.empty());

        AppException exception = assertThrows(AppException.class,
                () -> postService.updatePost(OWNER_ID, POST_ID,
                        new UpdatePostRequest("Tiêu đề mới", "Mô tả mới")));

        assertEquals(ErrorCode.POST_NOT_FOUND, exception.getErrorCode());
        assertEquals(HttpStatus.NOT_FOUND, exception.getHttpStatus());
        verifyNoInteractions(roomService, postMapper);
        verify(postRepository, never()).saveAndFlush(any(Post.class));
    }

    @Test
    void updatePost_rejectsPostOwnedByAnotherOwner() {
        when(postRepository.findById(POST_ID)).thenReturn(Optional.of(post()));
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), anyString()))
                .thenThrow(new AppException(ErrorCode.AUTH_FORBIDDEN,
                        "Bạn không có quyền cập nhật tin đăng này.", HttpStatus.FORBIDDEN));

        AppException exception = assertThrows(AppException.class,
                () -> postService.updatePost(OWNER_ID, POST_ID,
                        new UpdatePostRequest("Tiêu đề mới", "Mô tả mới")));

        assertEquals(ErrorCode.AUTH_FORBIDDEN, exception.getErrorCode());
        assertEquals(HttpStatus.FORBIDDEN, exception.getHttpStatus());
        verify(postRepository, never()).saveAndFlush(any(Post.class));
        verifyNoInteractions(postMapper);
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

    @Test
    void getMyPost_returnsDetailWithRoomHostelAndImages() {
        Post post = post();
        List<RoomImageResponse> images = images();
        PostDetailResponse expected = detailResponse(images);
        when(postRepository.findById(POST_ID)).thenReturn(Optional.of(post));
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), anyString())).thenReturn(room);
        when(roomImageService.getRoomImages(OWNER_ID, ROOM_ID)).thenReturn(images);
        when(postMapper.toDetailResponse(post, images)).thenReturn(expected);

        PostDetailResponse result = postService.getMyPost(OWNER_ID, POST_ID);

        assertSame(expected, result);
        verify(roomService).getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), anyString());
        verify(roomImageService).getRoomImages(OWNER_ID, ROOM_ID);
        verify(postMapper).toDetailResponse(post, images);
    }

    @Test
    void getMyPost_rejectsUnknownPost() {
        when(postRepository.findById(POST_ID)).thenReturn(Optional.empty());

        AppException exception = assertThrows(AppException.class,
                () -> postService.getMyPost(OWNER_ID, POST_ID));

        assertEquals(ErrorCode.POST_NOT_FOUND, exception.getErrorCode());
        assertEquals(HttpStatus.NOT_FOUND, exception.getHttpStatus());
        verifyNoInteractions(roomService, roomImageService, postMapper);
    }

    @Test
    void getMyPost_rejectsPostOwnedByAnotherOwner() {
        when(postRepository.findById(POST_ID)).thenReturn(Optional.of(post()));
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), anyString()))
                .thenThrow(new AppException(ErrorCode.AUTH_FORBIDDEN,
                        "Bạn không có quyền xem tin đăng này.", HttpStatus.FORBIDDEN));

        AppException exception = assertThrows(AppException.class,
                () -> postService.getMyPost(OWNER_ID, POST_ID));

        assertEquals(ErrorCode.AUTH_FORBIDDEN, exception.getErrorCode());
        assertEquals(HttpStatus.FORBIDDEN, exception.getHttpStatus());
        verifyNoInteractions(roomImageService, postMapper);
    }

    @Test
    void getActivePostByRoom_returnsActiveListing() {
        Post post = post();
        PostResponse expected = postResponse();
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), anyString())).thenReturn(room);
        when(postRepository.findFirstByRoom_IdAndStatusInOrderByCreatedAtDescIdDesc(
                ROOM_ID, PostStatus.ACTIVE_STATUSES)).thenReturn(Optional.of(post));
        when(postMapper.toResponse(post)).thenReturn(expected);

        PostResponse result = postService.getActivePostByRoom(OWNER_ID, ROOM_ID);

        assertSame(expected, result);
        verify(postRepository).findFirstByRoom_IdAndStatusInOrderByCreatedAtDescIdDesc(
                ROOM_ID, PostStatus.ACTIVE_STATUSES);
    }

    @Test
    void getActivePostByRoom_returnsNullWhenRoomHasNoActiveListing() {
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), anyString())).thenReturn(room);
        when(postRepository.findFirstByRoom_IdAndStatusInOrderByCreatedAtDescIdDesc(
                ROOM_ID, PostStatus.ACTIVE_STATUSES)).thenReturn(Optional.empty());

        PostResponse result = postService.getActivePostByRoom(OWNER_ID, ROOM_ID);

        assertNull(result);
        verifyNoInteractions(postMapper);
    }

    @Test
    void getActivePostByRoom_rejectsRoomOwnedByAnotherOwner() {
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), anyString()))
                .thenThrow(new AppException(ErrorCode.AUTH_FORBIDDEN,
                        "Bạn không có quyền xem tin đăng của phòng này.", HttpStatus.FORBIDDEN));

        AppException exception = assertThrows(AppException.class,
                () -> postService.getActivePostByRoom(OWNER_ID, ROOM_ID));

        assertEquals(ErrorCode.AUTH_FORBIDDEN, exception.getErrorCode());
        assertEquals(HttpStatus.FORBIDDEN, exception.getHttpStatus());
        verifyNoInteractions(postRepository, postMapper);
    }

    @Test
    void getPublishedPostDetail_returnsFeedDetailForPublishedPost() {
        Post post = post();
        PostFeedResponse expected = feedResponse("https://example.com/1.jpg");
        when(postRepository.findById(POST_ID)).thenReturn(Optional.of(post));
        RoomImage cover = roomImage(1L, "https://example.com/1.jpg", 0);
        when(roomImageRepository.findCoverCandidatesByRoomIds(List.of(ROOM_ID)))
                .thenReturn(List.of(cover));
        when(roomImageRepository.findByRoom_IdOrderBySortOrderAscIdAsc(ROOM_ID))
                .thenReturn(List.of(cover));
        when(postMapper.toFeedResponse(eq(post), eq("https://example.com/1.jpg"), any()))
                .thenReturn(expected);

        PostFeedResponse result = postService.getPublishedPostDetail(POST_ID);

        assertSame(expected, result);
        verify(postMapper).toFeedResponse(eq(post), eq("https://example.com/1.jpg"), any());
    }

    @Test
    void getPublishedPostDetail_rejectsUnknownPost() {
        when(postRepository.findById(POST_ID)).thenReturn(Optional.empty());

        AppException exception = assertThrows(AppException.class,
                () -> postService.getPublishedPostDetail(POST_ID));

        assertEquals(ErrorCode.POST_NOT_FOUND, exception.getErrorCode());
        assertEquals(HttpStatus.NOT_FOUND, exception.getHttpStatus());
        verifyNoInteractions(roomImageRepository, postMapper);
    }

    @Test
    void getPublishedPostDetail_rejectsNonPublishedPost() {
        Post post = post();
        post.setStatus(PostStatus.HIDDEN);
        when(postRepository.findById(POST_ID)).thenReturn(Optional.of(post));

        AppException exception = assertThrows(AppException.class,
                () -> postService.getPublishedPostDetail(POST_ID));

        assertEquals(ErrorCode.POST_NOT_FOUND, exception.getErrorCode());
        assertEquals(HttpStatus.NOT_FOUND, exception.getHttpStatus());
        verifyNoInteractions(roomImageRepository, postMapper);
    }

    @Test
    void getMyPosts_returnsOwnerPosts() {
        Post post = post();
        Page<Post> page = new PageImpl<>(List.of(post), PageRequest.of(0, 9), 1);
        when(postRepository.findByRoom_Hostel_Owner_Id(eq(OWNER_ID), any(Pageable.class)))
                .thenReturn(page);
        when(postMapper.toResponse(post)).thenReturn(postResponse());

        PageResponse<PostResponse> result = postService.getMyPosts(OWNER_ID, null,
                PageRequest.of(0, 9));

        assertEquals(1, result.content().size());
        assertEquals(1L, result.totalElements());
        assertEquals(0, result.page());
        verify(postRepository).findByRoom_Hostel_Owner_Id(eq(OWNER_ID), any(Pageable.class));
        verifyNoInteractions(roomService, roomImageService);
    }

    @Test
    void getMyPosts_searchesByKeywordWhenProvided() {
        Post post = post();
        Page<Post> page = new PageImpl<>(List.of(post), PageRequest.of(0, 9), 1);
        when(postRepository.searchByOwner(eq(OWNER_ID), eq("101"), any(Pageable.class)))
                .thenReturn(page);
        when(postMapper.toResponse(post)).thenReturn(postResponse());

        PageResponse<PostResponse> result = postService.getMyPosts(OWNER_ID, "  101  ",
                PageRequest.of(0, 9));

        assertEquals(1, result.content().size());
        verify(postRepository).searchByOwner(eq(OWNER_ID), eq("101"), any(Pageable.class));
        verify(postRepository, never())
                .findByRoom_Hostel_Owner_Id(eq(OWNER_ID), any(Pageable.class));
    }

    @Test
    void getMyPosts_clampsPageSizeAndAppliesNewestFirstSort() {
        when(postRepository.findByRoom_Hostel_Owner_Id(eq(OWNER_ID), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        PageResponse<PostResponse> result = postService.getMyPosts(OWNER_ID, "   ",
                PageRequest.of(2, 500));

        assertEquals(0, result.content().size());
        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(postRepository).findByRoom_Hostel_Owner_Id(eq(OWNER_ID), captor.capture());
        Pageable pageRequest = captor.getValue();
        assertEquals(2, pageRequest.getPageNumber());
        assertEquals(PageRequestUtils.MAX_PAGE_SIZE, pageRequest.getPageSize());
        assertEquals(Sort.Direction.DESC,
                pageRequest.getSort().getOrderFor("createdAt").getDirection());
        assertEquals(Sort.Direction.DESC,
                pageRequest.getSort().getOrderFor("id").getDirection());
    }

    @Test
    void getMyPosts_usesDefaultSizeAndPageForInvalidPageable() {
        Pageable invalid = mock(Pageable.class);
        when(invalid.getPageNumber()).thenReturn(-3);
        when(invalid.getPageSize()).thenReturn(0);
        when(postRepository.findByRoom_Hostel_Owner_Id(eq(OWNER_ID), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        postService.getMyPosts(OWNER_ID, null, invalid);

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(postRepository).findByRoom_Hostel_Owner_Id(eq(OWNER_ID), captor.capture());
        Pageable pageRequest = captor.getValue();
        assertEquals(0, pageRequest.getPageNumber());
        assertEquals(9, pageRequest.getPageSize());
    }

    @Test
    void getMyPosts_escapesLikeWildcardsInKeyword() {
        when(postRepository.searchByOwner(eq(OWNER_ID), eq("50!%!_!!"), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        postService.getMyPosts(OWNER_ID, " 50%_! ", PageRequest.of(0, 9));

        verify(postRepository).searchByOwner(eq(OWNER_ID), eq("50!%!_!!"),
                any(Pageable.class));
    }

    @Test
    void getPublishedFeed_returnsFeedPageWithFirstRoomImageAsCover() {
        Post post = post();
        Page<Post> page = new PageImpl<>(List.of(post), PageRequest.of(0, 6), 1);
        when(postRepository.findPublishedFeed(eq(PostStatus.PUBLISHED), eq(RoomStatus.AVAILABLE),
                eq(HostelStatus.ACTIVE), any(Pageable.class))).thenReturn(page);
        when(roomImageRepository.findCoverCandidatesByRoomIds(List.of(ROOM_ID)))
                .thenReturn(List.of(
                        roomImage(1L, "https://example.com/1.jpg", 0),
                        roomImage(2L, "https://example.com/2.jpg", 1)));
        PostFeedResponse expected = feedResponse("https://example.com/1.jpg");
        when(postMapper.toFeedResponse(post, "https://example.com/1.jpg")).thenReturn(expected);

        PageResponse<PostFeedResponse> result = postService.getPublishedFeed(
                PageRequest.of(0, 6));

        assertEquals(1, result.content().size());
        assertSame(expected, result.content().get(0));
        assertEquals(1L, result.totalElements());
        verify(postRepository).findPublishedFeed(eq(PostStatus.PUBLISHED), eq(RoomStatus.AVAILABLE),
                eq(HostelStatus.ACTIVE), any(Pageable.class));
        verify(roomImageRepository).findCoverCandidatesByRoomIds(List.of(ROOM_ID));
        verify(postMapper).toFeedResponse(post, "https://example.com/1.jpg");
    }

    @Test
    void getPublishedFeed_usesNullCoverWhenRoomHasNoImage() {
        Post post = post();
        when(postRepository.findPublishedFeed(eq(PostStatus.PUBLISHED), eq(RoomStatus.AVAILABLE),
                eq(HostelStatus.ACTIVE), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(post), PageRequest.of(0, 6), 1));
        when(roomImageRepository.findCoverCandidatesByRoomIds(List.of(ROOM_ID)))
                .thenReturn(List.of());
        PostFeedResponse expected = feedResponse(null);
        when(postMapper.toFeedResponse(post, null)).thenReturn(expected);

        PageResponse<PostFeedResponse> result = postService.getPublishedFeed(
                PageRequest.of(0, 6));

        assertSame(expected, result.content().get(0));
        verify(postMapper).toFeedResponse(post, null);
    }

    @Test
    void getPublishedFeed_skipsImageLookupForEmptyPage() {
        when(postRepository.findPublishedFeed(eq(PostStatus.PUBLISHED), eq(RoomStatus.AVAILABLE),
                eq(HostelStatus.ACTIVE), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        PageResponse<PostFeedResponse> result = postService.getPublishedFeed(
                PageRequest.of(0, 6));

        assertEquals(0, result.content().size());
        assertEquals(0L, result.totalElements());
        verifyNoInteractions(roomImageRepository, postMapper);
    }

    @Test
    void getPublishedFeed_clampsPageSizeAndAppliesNewestFirstSort() {
        when(postRepository.findPublishedFeed(eq(PostStatus.PUBLISHED), eq(RoomStatus.AVAILABLE),
                eq(HostelStatus.ACTIVE), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        postService.getPublishedFeed(PageRequest.of(2, 500));

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(postRepository).findPublishedFeed(eq(PostStatus.PUBLISHED), eq(RoomStatus.AVAILABLE),
                eq(HostelStatus.ACTIVE), captor.capture());
        Pageable pageRequest = captor.getValue();
        assertEquals(2, pageRequest.getPageNumber());
        assertEquals(PageRequestUtils.MAX_PAGE_SIZE, pageRequest.getPageSize());
        assertEquals(Sort.Direction.DESC,
                pageRequest.getSort().getOrderFor("createdAt").getDirection());
        assertEquals(Sort.Direction.DESC,
                pageRequest.getSort().getOrderFor("id").getDirection());
    }

    @Test
    void getListingManagement_returnsRoomsWithActiveListingAndAppliesFilters() {
        Post activePost = post();
        Post newerHiddenPost = new Post();
        newerHiddenPost.setId(77L);
        newerHiddenPost.setRoom(room);
        newerHiddenPost.setTitle("Tin cũ đã ẩn");
        newerHiddenPost.setStatus(PostStatus.HIDDEN);
        newerHiddenPost.setCreatedAt(LocalDateTime.now().plusDays(1));

        when(roomRepository.findOwnerRoomsForListingManagement(
                eq(OWNER_ID), eq("Phòng 101"), eq("PUBLISHED"),
                eq(PostStatus.ACTIVE_STATUSES), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(room), PageRequest.of(0, 10), 1));
        when(postRepository.findByRoom_IdInOrderByCreatedAtDescIdDesc(List.of(ROOM_ID)))
                .thenReturn(List.of(newerHiddenPost, activePost));
        when(roomImageRepository.findCoverCandidatesByRoomIds(List.of(ROOM_ID)))
                .thenReturn(List.of(roomImage(1L, "https://example.com/1.jpg", 0)));

        RoomListingManagementResponse expected = new RoomListingManagementResponse(
                ROOM_ID, "Phòng 101", RoomStatus.AVAILABLE, new BigDecimal("2000000"),
                new BigDecimal("1000000"), new BigDecimal("18.5"), HOSTEL_ID, "Nhà trọ An",
                new RoomListingManagementResponse.Listing(POST_ID, "Phòng 101 giá tốt",
                        PostStatus.PUBLISHED, "https://example.com/1.jpg",
                        activePost.getUpdatedAt()));
        when(postMapper.toRoomListingManagement(room, activePost, "https://example.com/1.jpg"))
                .thenReturn(expected);

        PageResponse<RoomListingManagementResponse> result = postService.getListingManagement(
                OWNER_ID, " Phòng 101 ", " published ", PageRequest.of(0, 10));

        assertEquals(1, result.content().size());
        assertSame(expected, result.content().get(0));
        assertEquals(1L, result.totalElements());
    }

    @Test
    void getListingManagement_mapsRoomsWithoutPostsToNullListing() {
        when(roomRepository.findOwnerRoomsForListingManagement(
                eq(OWNER_ID), eq(""), eq("NONE"),
                eq(PostStatus.ACTIVE_STATUSES), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(room), PageRequest.of(0, 10), 1));
        when(postRepository.findByRoom_IdInOrderByCreatedAtDescIdDesc(List.of(ROOM_ID)))
                .thenReturn(List.of());

        RoomListingManagementResponse expected = new RoomListingManagementResponse(
                ROOM_ID, "Phòng 101", RoomStatus.AVAILABLE, new BigDecimal("2000000"),
                new BigDecimal("1000000"), new BigDecimal("18.5"), HOSTEL_ID, "Nhà trọ An",
                null);
        when(postMapper.toRoomListingManagement(room, null, null)).thenReturn(expected);

        PageResponse<RoomListingManagementResponse> result = postService.getListingManagement(
                OWNER_ID, "   ", "none", PageRequest.of(0, 10));

        assertEquals(1, result.content().size());
        assertSame(expected, result.content().get(0));
        verifyNoInteractions(roomImageRepository);
    }

    @Test
    void getListingManagement_clampsPageSizeAndSortsByNewestHostelThenRoom() {
        when(roomRepository.findOwnerRoomsForListingManagement(
                eq(OWNER_ID), eq(""), eq(""),
                eq(PostStatus.ACTIVE_STATUSES), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        PageResponse<RoomListingManagementResponse> result = postService.getListingManagement(
                OWNER_ID, null, "không-hợp-lệ", PageRequest.of(3, 500));

        assertEquals(0, result.content().size());
        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(roomRepository).findOwnerRoomsForListingManagement(
                eq(OWNER_ID), eq(""), eq(""), eq(PostStatus.ACTIVE_STATUSES), captor.capture());
        Pageable pageRequest = captor.getValue();
        assertEquals(3, pageRequest.getPageNumber());
        assertEquals(PageRequestUtils.MAX_PAGE_SIZE, pageRequest.getPageSize());
        assertEquals(Sort.Direction.DESC,
                pageRequest.getSort().getOrderFor("hostel.createdAt").getDirection());
        assertEquals(Sort.Direction.DESC,
                pageRequest.getSort().getOrderFor("hostel.id").getDirection());
        assertEquals(Sort.Direction.ASC,
                pageRequest.getSort().getOrderFor("name").getDirection());
        assertEquals(Sort.Direction.ASC,
                pageRequest.getSort().getOrderFor("id").getDirection());
        verifyNoInteractions(postRepository, roomImageRepository, postMapper);
    }

    private CreatePostRequest request() {
        return new CreatePostRequest(ROOM_ID, "Phòng 101 giá tốt", "Phòng thoáng mát");
    }

    private RoomImage roomImage(Long id, String imageUrl, int sortOrder) {
        RoomImage image = new RoomImage();
        image.setId(id);
        image.setRoom(room);
        image.setImageUrl(imageUrl);
        image.setSortOrder(sortOrder);
        return image;
    }

    private PostFeedResponse feedResponse(String coverImageUrl) {
        return new PostFeedResponse(
                POST_ID,
                ROOM_ID,
                HOSTEL_ID,
                "Nhà trọ An",
                "1 Lê Lợi",
                null,
                "TP. Hồ Chí Minh",
                new BigDecimal("10.7769"),
                new BigDecimal("106.7009"),
                "Phòng 101",
                new BigDecimal("2000000"),
                new BigDecimal("1000000"),
                new BigDecimal("18.5"),
                "Phòng 101 giá tốt",
                "Phòng thoáng mát, gần trung tâm",
                coverImageUrl,
                List.of(),
                LocalDateTime.now(),
                null);
    }

    private Post post() {
        Post post = new Post();
        post.setId(POST_ID);
        post.setRoom(room);
        post.setTitle("Phòng 101 giá tốt");
        post.setDescription("Phòng thoáng mát, gần trung tâm");
        post.setStatus(PostStatus.PUBLISHED);
        post.setCreatedAt(LocalDateTime.now());
        return post;
    }

    private List<RoomImageResponse> images() {
        return List.of(
                new RoomImageResponse(1L, ROOM_ID, "https://example.com/1.jpg", 0,
                        LocalDateTime.now()),
                new RoomImageResponse(2L, ROOM_ID, "https://example.com/2.jpg", 1,
                        LocalDateTime.now()));
    }

    private PostDetailResponse detailResponse(List<RoomImageResponse> images) {
        return new PostDetailResponse(
                POST_ID,
                ROOM_ID,
                HOSTEL_ID,
                "Nhà trọ An",
                "1 Lê Lợi",
                null,
                "TP. Hồ Chí Minh",
                new BigDecimal("10.7769"),
                new BigDecimal("106.7009"),
                "Phòng 101",
                new BigDecimal("2000000"),
                new BigDecimal("1000000"),
                new BigDecimal("18.5"),
                RoomStatus.AVAILABLE,
                "Phòng 101 giá tốt",
                "Phòng thoáng mát, gần trung tâm",
                PostStatus.PUBLISHED,
                images,
                LocalDateTime.now(),
                null);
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

    @Test
    void deletePost_deletesOwnedPost() {
        Post post = post();
        when(postRepository.findById(POST_ID)).thenReturn(Optional.of(post));

        postService.deletePost(OWNER_ID, POST_ID);

        verify(roomService).getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), anyString());
        verify(postRepository).delete(post);
        verify(postRepository).flush();
        verifyNoInteractions(postMapper);
    }

    @Test
    void deletePost_rejectsUnknownPost() {
        when(postRepository.findById(POST_ID)).thenReturn(Optional.empty());

        AppException exception = assertThrows(AppException.class,
                () -> postService.deletePost(OWNER_ID, POST_ID));

        assertEquals(ErrorCode.POST_NOT_FOUND, exception.getErrorCode());
        assertEquals(HttpStatus.NOT_FOUND, exception.getHttpStatus());
        verifyNoInteractions(roomService, postMapper);
        verify(postRepository, never()).delete(any(Post.class));
        verify(postRepository, never()).flush();
    }

    @Test
    void deletePost_rejectsPostOwnedByAnotherOwner() {
        when(postRepository.findById(POST_ID)).thenReturn(Optional.of(post()));
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), anyString()))
                .thenThrow(new AppException(ErrorCode.AUTH_FORBIDDEN,
                        "Bạn không có quyền xoá tin đăng này.", HttpStatus.FORBIDDEN));

        AppException exception = assertThrows(AppException.class,
                () -> postService.deletePost(OWNER_ID, POST_ID));

        assertEquals(ErrorCode.AUTH_FORBIDDEN, exception.getErrorCode());
        assertEquals(HttpStatus.FORBIDDEN, exception.getHttpStatus());
        verify(postRepository, never()).delete(any(Post.class));
        verify(postRepository, never()).flush();
        verifyNoInteractions(postMapper);
    }

    @Test
    void deletePost_mapsRelatedDataConstraintViolationToConflict() {
        Post post = post();
        when(postRepository.findById(POST_ID)).thenReturn(Optional.of(post));
        doThrow(new DataIntegrityViolationException("post has reports"))
                .when(postRepository).delete(post);

        AppException exception = assertThrows(AppException.class,
                () -> postService.deletePost(OWNER_ID, POST_ID));

        assertEquals(ErrorCode.POST_DELETE_CONFLICT, exception.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, exception.getHttpStatus());
        verify(postRepository).delete(post);
        verify(postRepository, never()).flush();
    }

    @Test
    void updatePostStatus_hidesPublishedListing() {
        Post post = post();
        PostResponse expected = postResponse();
        when(postRepository.findById(POST_ID)).thenReturn(Optional.of(post));
        when(postRepository.saveAndFlush(post)).thenReturn(post);
        when(postMapper.toResponse(post)).thenReturn(expected);

        PostResponse result = postService.updatePostStatus(OWNER_ID, POST_ID,
                new UpdatePostStatusRequest(" hidden "));

        assertSame(expected, result);
        assertEquals(PostStatus.HIDDEN, post.getStatus());
        assertNotNull(post.getUpdatedAt());
        verify(roomService).getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), anyString());
        verify(postRepository).saveAndFlush(post);
        verify(postRepository, never()).existsByRoom_IdAndStatusIn(any(), any());
    }

    @Test
    void updatePostStatus_publishesHiddenListingForAvailableRoom() {
        Post post = post();
        post.setStatus(PostStatus.HIDDEN);
        PostResponse expected = postResponse();
        when(postRepository.findById(POST_ID)).thenReturn(Optional.of(post));
        when(postRepository.saveAndFlush(post)).thenReturn(post);
        when(postMapper.toResponse(post)).thenReturn(expected);

        PostResponse result = postService.updatePostStatus(OWNER_ID, POST_ID,
                new UpdatePostStatusRequest(PostStatus.PUBLISHED));

        assertSame(expected, result);
        assertEquals(PostStatus.PUBLISHED, post.getStatus());
        assertNotNull(post.getUpdatedAt());
        verify(postRepository).existsByRoom_IdAndStatusIn(ROOM_ID, PostStatus.ACTIVE_STATUSES);
        verify(postRepository).saveAndFlush(post);
    }

    @Test
    void updatePostStatus_returnsCurrentListingWhenStatusIsUnchanged() {
        Post post = post();
        PostResponse expected = postResponse();
        when(postRepository.findById(POST_ID)).thenReturn(Optional.of(post));
        when(postMapper.toResponse(post)).thenReturn(expected);

        PostResponse result = postService.updatePostStatus(OWNER_ID, POST_ID,
                new UpdatePostStatusRequest(PostStatus.PUBLISHED));

        assertSame(expected, result);
        assertEquals(PostStatus.PUBLISHED, post.getStatus());
        assertNull(post.getUpdatedAt());
        verify(postRepository, never()).existsByRoom_IdAndStatusIn(any(), any());
        verify(postRepository, never()).saveAndFlush(any(Post.class));
    }

    @Test
    void updatePostStatus_rejectsUnknownPost() {
        when(postRepository.findById(POST_ID)).thenReturn(Optional.empty());

        AppException exception = assertThrows(AppException.class,
                () -> postService.updatePostStatus(OWNER_ID, POST_ID,
                        new UpdatePostStatusRequest(PostStatus.HIDDEN)));

        assertEquals(ErrorCode.POST_NOT_FOUND, exception.getErrorCode());
        assertEquals(HttpStatus.NOT_FOUND, exception.getHttpStatus());
        verifyNoInteractions(roomService, postMapper);
        verify(postRepository, never()).saveAndFlush(any(Post.class));
    }

    @Test
    void updatePostStatus_rejectsPostOwnedByAnotherOwner() {
        when(postRepository.findById(POST_ID)).thenReturn(Optional.of(post()));
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), anyString()))
                .thenThrow(new AppException(ErrorCode.AUTH_FORBIDDEN,
                        "Bạn không có quyền thay đổi trạng thái tin đăng này.",
                        HttpStatus.FORBIDDEN));

        AppException exception = assertThrows(AppException.class,
                () -> postService.updatePostStatus(OWNER_ID, POST_ID,
                        new UpdatePostStatusRequest(PostStatus.HIDDEN)));

        assertEquals(ErrorCode.AUTH_FORBIDDEN, exception.getErrorCode());
        assertEquals(HttpStatus.FORBIDDEN, exception.getHttpStatus());
        verify(postRepository, never()).saveAndFlush(any(Post.class));
        verifyNoInteractions(postMapper);
    }

    @Test
    void updatePostStatus_rejectsPublishingWhenRoomIsNotAvailable() {
        Post post = post();
        post.setStatus(PostStatus.HIDDEN);
        room.setStatus(RoomStatus.RENTED);
        when(postRepository.findById(POST_ID)).thenReturn(Optional.of(post));

        AppException exception = assertThrows(AppException.class,
                () -> postService.updatePostStatus(OWNER_ID, POST_ID,
                        new UpdatePostStatusRequest(PostStatus.PUBLISHED)));

        assertEquals(ErrorCode.POST_ROOM_NOT_AVAILABLE, exception.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, exception.getHttpStatus());
        assertEquals(PostStatus.HIDDEN, post.getStatus());
        verify(postRepository, never()).existsByRoom_IdAndStatusIn(any(), any());
        verify(postRepository, never()).saveAndFlush(any(Post.class));
        verifyNoInteractions(postMapper);
    }

    @Test
    void updatePostStatus_rejectsPublishingWhenRoomHasAnotherActiveListing() {
        Post post = post();
        post.setStatus(PostStatus.HIDDEN);
        when(postRepository.findById(POST_ID)).thenReturn(Optional.of(post));
        when(postRepository.existsByRoom_IdAndStatusIn(ROOM_ID, PostStatus.ACTIVE_STATUSES))
                .thenReturn(true);

        AppException exception = assertThrows(AppException.class,
                () -> postService.updatePostStatus(OWNER_ID, POST_ID,
                        new UpdatePostStatusRequest(PostStatus.PUBLISHED)));

        assertEquals(ErrorCode.POST_ALREADY_EXISTS, exception.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, exception.getHttpStatus());
        assertEquals(PostStatus.HIDDEN, post.getStatus());
        verify(postRepository, never()).saveAndFlush(any(Post.class));
        verifyNoInteractions(postMapper);
    }

    @Test
    void updatePostStatus_rejectsHidingListingThatIsNotPublished() {
        Post post = post();
        post.setStatus(PostStatus.RENTED);
        when(postRepository.findById(POST_ID)).thenReturn(Optional.of(post));

        AppException exception = assertThrows(AppException.class,
                () -> postService.updatePostStatus(OWNER_ID, POST_ID,
                        new UpdatePostStatusRequest(PostStatus.HIDDEN)));

        assertEquals(ErrorCode.POST_STATUS_UPDATE_CONFLICT, exception.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, exception.getHttpStatus());
        assertEquals(PostStatus.RENTED, post.getStatus());
        verify(postRepository, never()).saveAndFlush(any(Post.class));
        verifyNoInteractions(postMapper);
    }

    @Test
    void updatePostStatus_rejectsPublishingListingThatIsNotHidden() {
        Post post = post();
        post.setStatus(PostStatus.REJECTED);
        when(postRepository.findById(POST_ID)).thenReturn(Optional.of(post));

        AppException exception = assertThrows(AppException.class,
                () -> postService.updatePostStatus(OWNER_ID, POST_ID,
                        new UpdatePostStatusRequest(PostStatus.PUBLISHED)));

        assertEquals(ErrorCode.POST_STATUS_UPDATE_CONFLICT, exception.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, exception.getHttpStatus());
        assertEquals(PostStatus.REJECTED, post.getStatus());
        verify(postRepository, never()).existsByRoom_IdAndStatusIn(any(), any());
        verify(postRepository, never()).saveAndFlush(any(Post.class));
        verifyNoInteractions(postMapper);
    }

    @Test
    void updatePostStatus_rejectsUnsupportedStatus() {
        Post post = post();
        when(postRepository.findById(POST_ID)).thenReturn(Optional.of(post));

        AppException exception = assertThrows(AppException.class,
                () -> postService.updatePostStatus(OWNER_ID, POST_ID,
                        new UpdatePostStatusRequest(PostStatus.DRAFT)));

        assertEquals(ErrorCode.VALIDATION_FAILED, exception.getErrorCode());
        assertEquals(HttpStatus.BAD_REQUEST, exception.getHttpStatus());
        assertEquals(PostStatus.PUBLISHED, post.getStatus());
        verify(postRepository, never()).existsByRoom_IdAndStatusIn(any(), any());
        verify(postRepository, never()).saveAndFlush(any(Post.class));
        verifyNoInteractions(postMapper);
    }

    @Test
    void updatePostStatus_mapsActiveListingConstraintViolationToConflict() {
        Post post = post();
        post.setStatus(PostStatus.HIDDEN);
        when(postRepository.findById(POST_ID)).thenReturn(Optional.of(post));
        when(postRepository.saveAndFlush(post))
                .thenThrow(new DataIntegrityViolationException("duplicate active post"));

        AppException exception = assertThrows(AppException.class,
                () -> postService.updatePostStatus(OWNER_ID, POST_ID,
                        new UpdatePostStatusRequest(PostStatus.PUBLISHED)));

        assertEquals(ErrorCode.POST_ALREADY_EXISTS, exception.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, exception.getHttpStatus());
        verify(postRepository).saveAndFlush(post);
        verifyNoInteractions(postMapper);
    }

    @Test
    void getAdminPosts_returnsFilteredPostsPage() {
        Post post = post();
        Page<Post> page = new PageImpl<>(List.of(post), PageRequest.of(0, 10), 1);
        when(postRepository.searchForAdmin(eq(OWNER_ID), eq(HOSTEL_ID), eq(PostStatus.PUBLISHED), eq("phòng"), any(Pageable.class)))
                .thenReturn(page);
        when(roomImageRepository.findCoverCandidatesByRoomIds(List.of(ROOM_ID)))
                .thenReturn(List.of(roomImage(1L, "https://example.com/cover.jpg", 0)));

        rentalhub_be.dto.posts.AdminPostResponse adminResponse = new rentalhub_be.dto.posts.AdminPostResponse(
                POST_ID, "Phòng 101 giá tốt", "Mô tả", PostStatus.PUBLISHED,
                LocalDateTime.now(), null, ROOM_ID, "Phòng 101",
                new BigDecimal("2000000"), new BigDecimal("1000000"), new BigDecimal("18.5"),
                RoomStatus.AVAILABLE, HOSTEL_ID, "Nhà trọ An", "1 Lê Lợi", null, "TP. Hồ Chí Minh",
                OWNER_ID, "Nguyễn Văn Chủ", "owner@example.com", null, null,
                "https://example.com/cover.jpg", List.of());
        when(postMapper.toAdminResponse(eq(post), eq("https://example.com/cover.jpg"), any()))
                .thenReturn(adminResponse);

        PageResponse<rentalhub_be.dto.posts.AdminPostResponse> result = postService.getAdminPosts(
                OWNER_ID, HOSTEL_ID, "PUBLISHED", " phòng ", PageRequest.of(0, 10));

        assertEquals(1, result.content().size());
        assertEquals(POST_ID, result.content().get(0).id());
        assertEquals(1L, result.totalElements());
    }

    @Test
    void updateAdminPostStatus_approvesPendingPost() {
        Post post = post();
        post.setStatus(PostStatus.PENDING_REVIEW);
        when(postRepository.findById(POST_ID)).thenReturn(Optional.of(post));
        when(postRepository.findByRoom_IdInOrderByCreatedAtDescIdDesc(List.of(ROOM_ID)))
                .thenReturn(List.of(post));
        when(postRepository.saveAndFlush(post)).thenReturn(post);

        rentalhub_be.dto.posts.AdminPostResponse adminResponse = new rentalhub_be.dto.posts.AdminPostResponse(
                POST_ID, "Phòng 101 giá tốt", "Mô tả", PostStatus.PUBLISHED,
                LocalDateTime.now(), null, ROOM_ID, "Phòng 101",
                new BigDecimal("2000000"), new BigDecimal("1000000"), new BigDecimal("18.5"),
                RoomStatus.AVAILABLE, HOSTEL_ID, "Nhà trọ An", "1 Lê Lợi", null, "TP. Hồ Chí Minh",
                OWNER_ID, "Nguyễn Văn Chủ", "owner@example.com", null, null,
                null, List.of());
        when(postMapper.toAdminResponse(eq(post), any(), any())).thenReturn(adminResponse);

        rentalhub_be.dto.posts.AdminPostResponse result = postService.updateAdminPostStatus(
                POST_ID, new AdminPostStatusRequest(PostStatus.PUBLISHED));

        assertNotNull(result);
        assertEquals(PostStatus.PUBLISHED, post.getStatus());
        verify(postRepository).saveAndFlush(post);
    }

    @Test
    void updateAdminPostStatus_rejectsPendingPost() {
        Post post = post();
        post.setStatus(PostStatus.PENDING_REVIEW);
        when(postRepository.findById(POST_ID)).thenReturn(Optional.of(post));
        when(postRepository.saveAndFlush(post)).thenReturn(post);
        when(postMapper.toAdminResponse(eq(post), any(), any()))
                .thenReturn(new rentalhub_be.dto.posts.AdminPostResponse(
                        POST_ID, "Phòng 101 giá tốt", "Mô tả", PostStatus.REJECTED,
                        LocalDateTime.now(), null, ROOM_ID, "Phòng 101",
                        new BigDecimal("2000000"), new BigDecimal("1000000"), new BigDecimal("18.5"),
                        RoomStatus.AVAILABLE, HOSTEL_ID, "Nhà trọ An", "1 Lê Lợi", null, "TP. Hồ Chí Minh",
                        OWNER_ID, "Nguyễn Văn Chủ", "owner@example.com", null, null,
                        null, List.of()));

        rentalhub_be.dto.posts.AdminPostResponse result = postService.rejectPost(POST_ID);

        assertEquals(PostStatus.REJECTED, post.getStatus());
        assertEquals(PostStatus.REJECTED, result.status());
        verify(postRepository).saveAndFlush(post);
    }

    @Test
    void updateAdminPostStatus_rejectsUnsupportedStatus() {
        Post post = post();
        post.setStatus(PostStatus.PENDING_REVIEW);
        when(postRepository.findById(POST_ID)).thenReturn(Optional.of(post));

        AppException exception = assertThrows(AppException.class,
                () -> postService.updateAdminPostStatus(POST_ID,
                        new AdminPostStatusRequest("ARCHIVED")));

        assertEquals(ErrorCode.VALIDATION_FAILED, exception.getErrorCode());
        verify(postRepository, never()).saveAndFlush(any(Post.class));
    }
}
