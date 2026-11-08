package rentalhub_be.services.impl;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rentalhub_be.common.constant.HostelStatus;
import rentalhub_be.common.constant.PostStatus;
import rentalhub_be.common.constant.RoomStatus;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.common.util.PageRequestUtils;
import rentalhub_be.dto.posts.CreatePostRequest;
import rentalhub_be.dto.posts.PostDetailResponse;
import rentalhub_be.dto.posts.PostFeedResponse;
import rentalhub_be.dto.posts.PostResponse;
import rentalhub_be.dto.posts.UpdatePostRequest;
import rentalhub_be.dto.posts.UpdatePostStatusRequest;
import rentalhub_be.entities.Post;
import rentalhub_be.entities.Room;
import rentalhub_be.entities.RoomImage;
import rentalhub_be.mapper.PostMapper;
import rentalhub_be.repository.PostRepository;
import rentalhub_be.repository.RoomImageRepository;
import rentalhub_be.services.PostService;
import rentalhub_be.services.RoomImageService;
import rentalhub_be.services.RoomService;

@Service
public class PostServiceImpl implements PostService {

    private static final int DEFAULT_PAGE_SIZE = 9;
    private static final int DEFAULT_FEED_PAGE_SIZE = 6;

    private final PostRepository postRepository;
    private final RoomService roomService;
    private final RoomImageService roomImageService;
    private final RoomImageRepository roomImageRepository;
    private final PostMapper postMapper;

    public PostServiceImpl(PostRepository postRepository, RoomService roomService,
            RoomImageService roomImageService, RoomImageRepository roomImageRepository,
            PostMapper postMapper) {
        this.postRepository = postRepository;
        this.roomService = roomService;
        this.roomImageService = roomImageService;
        this.roomImageRepository = roomImageRepository;
        this.postMapper = postMapper;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Long> getActiveRoomIds(Long ownerId, Long hostelId) {
        // Đồng thời kiểm tra nhà trọ thuộc sở hữu của chủ trọ hiện tại.
        roomService.getMyHostelRooms(ownerId, hostelId);
        return postRepository.findRoomIdsByHostelIdAndStatusIn(hostelId,
                PostStatus.ACTIVE_STATUSES);
    }

    @Override
    @Transactional
    public PostResponse createPost(Long ownerId, CreatePostRequest request) {
        Room room = roomService.getOwnedRoom(ownerId, request.roomId(),
                "Bạn không có quyền đăng tin cho phòng này.");

        if (!RoomStatus.AVAILABLE.equals(room.getStatus())) {
            throw new AppException(ErrorCode.POST_ROOM_NOT_AVAILABLE,
                    "Phòng không ở trạng thái sẵn cho thuê nên chưa thể đăng tin.",
                    HttpStatus.CONFLICT);
        }

        if (postRepository.existsByRoom_IdAndStatusIn(room.getId(), PostStatus.ACTIVE_STATUSES)) {
            throw new AppException(ErrorCode.POST_ALREADY_EXISTS,
                    "Phòng đã có tin đăng đang hoạt động. Vui lòng quản lý tin đăng hiện có.",
                    HttpStatus.CONFLICT);
        }

        Post post = new Post();
        post.setRoom(room);
        post.setTitle(request.title());
        post.setDescription(request.description());
        post.setStatus(PostStatus.PUBLISHED);

        try {
            return postMapper.toResponse(postRepository.saveAndFlush(post));
        } catch (DataIntegrityViolationException exception) {
            throw new AppException(ErrorCode.POST_ALREADY_EXISTS,
                    "Phòng đã có tin đăng đang hoạt động. Vui lòng quản lý tin đăng hiện có.",
                    HttpStatus.CONFLICT);
        }
    }

    @Override
    @Transactional
    public PostResponse updatePost(Long ownerId, Long postId, UpdatePostRequest request) {
        Post post = postRepository.findById(postId)
                .orElseThrow(() -> new AppException(ErrorCode.POST_NOT_FOUND,
                        "Không tìm thấy tin đăng.", HttpStatus.NOT_FOUND));

        roomService.getOwnedRoom(ownerId, post.getRoom().getId(),
                "Bạn không có quyền cập nhật tin đăng này.");

        post.setTitle(request.title());
        post.setDescription(request.description());
        post.setUpdatedAt(LocalDateTime.now());

        return postMapper.toResponse(postRepository.saveAndFlush(post));
    }

    @Override
    @Transactional(readOnly = true)
    public PostDetailResponse getMyPost(Long ownerId, Long postId) {
        Post post = postRepository.findById(postId)
                .orElseThrow(() -> new AppException(ErrorCode.POST_NOT_FOUND,
                        "Không tìm thấy tin đăng.", HttpStatus.NOT_FOUND));

        Room room = post.getRoom();
        roomService.getOwnedRoom(ownerId, room.getId(),
                "Bạn không có quyền xem tin đăng này.");

        return postMapper.toDetailResponse(post,
                roomImageService.getRoomImages(ownerId, room.getId()));
    }

    @Override
    @Transactional(readOnly = true)
    public PostResponse getActivePostByRoom(Long ownerId, Long roomId) {
        roomService.getOwnedRoom(ownerId, roomId,
                "Bạn không có quyền xem tin đăng của phòng này.");

        return postRepository.findFirstByRoom_IdAndStatusInOrderByCreatedAtDescIdDesc(
                roomId, PostStatus.ACTIVE_STATUSES)
                .map(postMapper::toResponse)
                .orElse(null);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<PostResponse> getMyPosts(Long ownerId, String keyword, Pageable pageable) {
        Pageable pageRequest = PageRequestUtils.sanitize(pageable, DEFAULT_PAGE_SIZE);
        String normalizedKeyword = PageRequestUtils.normalizeKeyword(keyword);
        Page<Post> posts = normalizedKeyword.isEmpty()
                ? postRepository.findByRoom_Hostel_Owner_Id(ownerId, pageRequest)
                : postRepository.searchByOwner(ownerId,
                        PageRequestUtils.escapeLikePattern(normalizedKeyword), pageRequest);

        return PageResponse.of(posts.map(postMapper::toResponse));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<PostFeedResponse> getPublishedFeed(Pageable pageable) {
        Pageable pageRequest = PageRequestUtils.sanitize(pageable, DEFAULT_FEED_PAGE_SIZE);
        Page<Post> posts = postRepository.findPublishedFeed(PostStatus.PUBLISHED,
                RoomStatus.AVAILABLE, HostelStatus.ACTIVE, pageRequest);

        Map<Long, String> coverImages = coverImagesByRoomId(posts.getContent());
        return PageResponse.of(posts.map(post -> postMapper.toFeedResponse(post,
                coverImages.get(post.getRoom().getId()))));
    }

    private Map<Long, String> coverImagesByRoomId(List<Post> posts) {
        List<Long> roomIds = posts.stream()
                .map(post -> post.getRoom().getId())
                .distinct()
                .toList();
        if (roomIds.isEmpty()) {
            return Map.of();
        }

        return roomImageRepository.findCoverCandidatesByRoomIds(roomIds)
                .stream()
                .collect(Collectors.toMap(
                        image -> image.getRoom().getId(),
                        RoomImage::getImageUrl,
                        (first, ignored) -> first));
    }

    @Override
    @Transactional(readOnly = true)
    public PostFeedResponse getPublishedPostDetail(Long postId) {
        Post post = postRepository.findById(postId)
                .orElseThrow(() -> new AppException(ErrorCode.POST_NOT_FOUND,
                        "Không tìm thấy tin đăng.", HttpStatus.NOT_FOUND));

        if (!PostStatus.PUBLISHED.equals(post.getStatus())) {
            throw new AppException(ErrorCode.POST_NOT_FOUND,
                    "Tin đăng này hiện không hiển thị.", HttpStatus.NOT_FOUND);
        }

        String coverImage = coverImagesByRoomId(List.of(post))
                .getOrDefault(post.getRoom().getId(), null);
        return postMapper.toFeedResponse(post, coverImage);
    }

    @Override
    @Transactional
    public void deletePost(Long ownerId, Long postId) {
        Post post = postRepository.findById(postId)
                .orElseThrow(() -> new AppException(ErrorCode.POST_NOT_FOUND,
                        "Không tìm thấy tin đăng.", HttpStatus.NOT_FOUND));

        roomService.getOwnedRoom(ownerId, post.getRoom().getId(),
                "Bạn không có quyền xoá tin đăng này.");

        try {
            postRepository.delete(post);
            postRepository.flush();
        } catch (DataIntegrityViolationException exception) {
            throw new AppException(ErrorCode.POST_DELETE_CONFLICT,
                    "Không thể xoá tin đăng đang có báo cáo hoặc dữ liệu kiểm duyệt liên quan. Hãy xử lý trước khi xoá.",
                    HttpStatus.CONFLICT);
        }
    }

    @Override
    @Transactional
    public PostResponse updatePostStatus(Long ownerId, Long postId, UpdatePostStatusRequest request) {
        Post post = postRepository.findById(postId)
                .orElseThrow(() -> new AppException(ErrorCode.POST_NOT_FOUND,
                        "Không tìm thấy tin đăng.", HttpStatus.NOT_FOUND));

        Room room = post.getRoom();
        roomService.getOwnedRoom(ownerId, room.getId(),
                "Bạn không có quyền thay đổi trạng thái tin đăng này.");

        String status = request.status();
        if (!PostStatus.PUBLISHED.equals(status) && !PostStatus.HIDDEN.equals(status)) {
            throw new AppException(ErrorCode.VALIDATION_FAILED,
                    "Trạng thái chỉ nhận giá trị PUBLISHED hoặc HIDDEN",
                    HttpStatus.BAD_REQUEST);
        }

        if (status.equals(post.getStatus())) {
            return postMapper.toResponse(post);
        }

        if (PostStatus.PUBLISHED.equals(status)) {
            if (!PostStatus.HIDDEN.equals(post.getStatus())) {
                throw new AppException(ErrorCode.POST_STATUS_UPDATE_CONFLICT,
                        "Chỉ có thể hiển thị lại tin đăng đang ẩn.",
                        HttpStatus.CONFLICT);
            }

            if (!RoomStatus.AVAILABLE.equals(room.getStatus())) {
                throw new AppException(ErrorCode.POST_ROOM_NOT_AVAILABLE,
                        "Phòng không ở trạng thái sẵn cho thuê nên chưa thể đăng tin.",
                        HttpStatus.CONFLICT);
            }

            if (postRepository.existsByRoom_IdAndStatusIn(room.getId(),
                    PostStatus.ACTIVE_STATUSES)) {
                throw new AppException(ErrorCode.POST_ALREADY_EXISTS,
                        "Phòng đã có tin đăng đang hoạt động. Vui lòng quản lý tin đăng hiện có.",
                        HttpStatus.CONFLICT);
            }
        } else if (!PostStatus.PUBLISHED.equals(post.getStatus())) {
            throw new AppException(ErrorCode.POST_STATUS_UPDATE_CONFLICT,
                    "Chỉ có thể ẩn tin đăng đang hiển thị.",
                    HttpStatus.CONFLICT);
        }

        post.setStatus(status);
        post.setUpdatedAt(LocalDateTime.now());

        if (PostStatus.PUBLISHED.equals(status)) {
            try {
                return postMapper.toResponse(postRepository.saveAndFlush(post));
            } catch (DataIntegrityViolationException exception) {
                throw new AppException(ErrorCode.POST_ALREADY_EXISTS,
                        "Phòng đã có tin đăng đang hoạt động. Vui lòng quản lý tin đăng hiện có.",
                        HttpStatus.CONFLICT);
            }
        }

        return postMapper.toResponse(postRepository.saveAndFlush(post));
    }
}
