package rentalhub_be.services.impl;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rentalhub_be.ai.index.AiSearchIndexPublisher;
import rentalhub_be.common.constant.HostelStatus;
import rentalhub_be.common.constant.PostStatus;
import rentalhub_be.common.constant.RoomStatus;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.common.util.PageRequestUtils;
import rentalhub_be.dto.posts.AdminPostResponse;
import rentalhub_be.dto.posts.AdminPostStatusRequest;
import rentalhub_be.dto.posts.CreatePostRequest;
import rentalhub_be.dto.posts.HostelOptionResponse;
import rentalhub_be.dto.posts.OwnerOptionResponse;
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
import rentalhub_be.repository.HostelRepository;
import rentalhub_be.repository.PostRepository;
import rentalhub_be.repository.RoomImageRepository;
import rentalhub_be.repository.RoomRepository;
import rentalhub_be.repository.UserRepository;
import rentalhub_be.services.PostService;
import rentalhub_be.services.RoomImageService;
import rentalhub_be.services.RoomService;

@Service
public class PostServiceImpl implements PostService {

    private static final int DEFAULT_PAGE_SIZE = 9;
    private static final int DEFAULT_FEED_PAGE_SIZE = 6;
    private static final int DEFAULT_MANAGEMENT_PAGE_SIZE = 10;
    private static final String LISTING_STATUS_NONE = "NONE";
    private static final List<String> LISTING_STATUSES = List.of(
            PostStatus.DRAFT, PostStatus.PENDING_REVIEW, PostStatus.PUBLISHED,
            PostStatus.RENTED, PostStatus.HIDDEN, PostStatus.REJECTED, PostStatus.ARCHIVED);

    private final PostRepository postRepository;
    private final RoomService roomService;
    private final RoomImageService roomImageService;
    private final RoomImageRepository roomImageRepository;
    private final RoomRepository roomRepository;
    private final PostMapper postMapper;
    private final AiSearchIndexPublisher aiSearchIndexPublisher;
    private final UserRepository userRepository;
    private final HostelRepository hostelRepository;

    @Autowired
    public PostServiceImpl(PostRepository postRepository, RoomService roomService,
            RoomImageService roomImageService, RoomImageRepository roomImageRepository,
            RoomRepository roomRepository, PostMapper postMapper,
            AiSearchIndexPublisher aiSearchIndexPublisher,
            UserRepository userRepository, HostelRepository hostelRepository) {
        this.postRepository = postRepository;
        this.roomService = roomService;
        this.roomImageService = roomImageService;
        this.roomImageRepository = roomImageRepository;
        this.roomRepository = roomRepository;
        this.postMapper = postMapper;
        this.aiSearchIndexPublisher = aiSearchIndexPublisher;
        this.userRepository = userRepository;
        this.hostelRepository = hostelRepository;
    }

    public PostServiceImpl(PostRepository postRepository, RoomService roomService,
            RoomImageService roomImageService, RoomImageRepository roomImageRepository,
            RoomRepository roomRepository, PostMapper postMapper,
            AiSearchIndexPublisher aiSearchIndexPublisher) {
        this(postRepository, roomService, roomImageService, roomImageRepository,
                roomRepository, postMapper, aiSearchIndexPublisher, null, null);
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
        // Chủ trọ tạo tin KHÔNG được công khai ngay: tin vào hàng đợi chờ Admin duyệt.
        // PENDING_REVIEW cũng nằm trong ACTIVE_STATUSES nên phòng đã được "giữ chỗ" cho tin này.
        post.setStatus(PostStatus.PENDING_REVIEW);

        try {
            Post saved = postRepository.saveAndFlush(post);
            aiSearchIndexPublisher.postChanged(saved.getId());
            return postMapper.toResponse(saved);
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
        // Nội dung thay đổi nên phải được Admin duyệt lại: tin đang hiển thị,
        // đang ẩn hoặc đã bị từ chối quay về hàng đợi chờ duyệt (tạm rời khỏi sàn).
        // Tin đang chờ duyệt giữ nguyên; tin đã thuê giữ nguyên vì không hiển thị công khai.
        if (PostStatus.PUBLISHED.equals(post.getStatus())
                || PostStatus.HIDDEN.equals(post.getStatus())
                || PostStatus.REJECTED.equals(post.getStatus())) {
            post.setStatus(PostStatus.PENDING_REVIEW);
        }
        post.setUpdatedAt(LocalDateTime.now());

        Post saved = postRepository.saveAndFlush(post);
        aiSearchIndexPublisher.postChanged(saved.getId());
        return postMapper.toResponse(saved);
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
    public PageResponse<RoomListingManagementResponse> getListingManagement(
            Long ownerId, String keyword, String status, Pageable pageable) {
        Sort sort = Sort.by(Sort.Direction.DESC, "hostel.createdAt")
                .and(Sort.by(Sort.Direction.DESC, "hostel.id"))
                .and(Sort.by(Sort.Direction.ASC, "name"))
                .and(Sort.by(Sort.Direction.ASC, "id"));
        Pageable pageRequest = PageRequestUtils.sanitize(pageable,
                DEFAULT_MANAGEMENT_PAGE_SIZE, sort);
        String escapedKeyword = PageRequestUtils.escapeLikePattern(
                PageRequestUtils.normalizeKeyword(keyword));
        String normalizedStatus = normalizedListingStatus(status);

        Page<Room> rooms = roomRepository.findOwnerRoomsForListingManagement(
                ownerId, escapedKeyword, normalizedStatus, PostStatus.ACTIVE_STATUSES,
                pageRequest);

        Map<Long, Post> currentPosts = currentPostsByRoomId(
                rooms.getContent().stream().map(Room::getId).toList());
        Map<Long, String> coverImages = coverImagesByRoomId(List.copyOf(currentPosts.values()));

        return PageResponse.of(rooms.map(room -> postMapper.toRoomListingManagement(
                room, currentPosts.get(room.getId()), coverImages.get(room.getId()))));
    }

    /** Rỗng = tất cả; {@code NONE} = phòng chưa có tin hoạt động; còn lại là trạng thái tin. */
    private String normalizedListingStatus(String status) {
        if (status == null || status.isBlank()) {
            return "";
        }
        String normalized = status.trim().toUpperCase();
        if (LISTING_STATUS_NONE.equals(normalized) || LISTING_STATUSES.contains(normalized)) {
            return normalized;
        }
        return "";
    }

    /** Tin đăng "hiện tại" của mỗi phòng: ưu tiên tin đang hoạt động, ngược lại tin mới nhất. */
    private Map<Long, Post> currentPostsByRoomId(Collection<Long> roomIds) {
        if (roomIds.isEmpty()) {
            return Map.of();
        }

        Map<Long, Post> result = new LinkedHashMap<>();
        for (Post post : postRepository.findByRoom_IdInOrderByCreatedAtDescIdDesc(roomIds)) {
            Long roomId = post.getRoom().getId();
            Post existing = result.get(roomId);
            boolean postActive = PostStatus.ACTIVE_STATUSES.contains(post.getStatus());
            boolean existingActive = existing != null
                    && PostStatus.ACTIVE_STATUSES.contains(existing.getStatus());
            if (existing == null || (postActive && !existingActive)) {
                result.put(roomId, post);
            }
        }
        return result;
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
        return postMapper.toFeedResponse(post, coverImage, roomImages(post.getRoom().getId()));
    }

    /** Ảnh phòng theo thứ tự hiển thị, dùng cho trang xem chi tiết dành cho người thuê. */
    private List<RoomImageResponse> roomImages(Long roomId) {
        return roomImageRepository.findByRoom_IdOrderBySortOrderAscIdAsc(roomId).stream()
                .map(image -> new RoomImageResponse(
                        image.getId(),
                        roomId,
                        image.getImageUrl(),
                        image.getSortOrder(),
                        image.getCreatedAt()))
                .toList();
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

        aiSearchIndexPublisher.postDeleted(postId);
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
                Post saved = postRepository.saveAndFlush(post);
                aiSearchIndexPublisher.postChanged(saved.getId());
                return postMapper.toResponse(saved);
            } catch (DataIntegrityViolationException exception) {
                throw new AppException(ErrorCode.POST_ALREADY_EXISTS,
                        "Phòng đã có tin đăng đang hoạt động. Vui lòng quản lý tin đăng hiện có.",
                        HttpStatus.CONFLICT);
            }
        }

        Post saved = postRepository.saveAndFlush(post);
        aiSearchIndexPublisher.postChanged(saved.getId());
        return postMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AdminPostResponse> getAdminPosts(
            Long ownerId, Long hostelId, String status, String keyword, Pageable pageable) {
        String cleanKeyword = (keyword != null && !keyword.trim().isBlank()) ? keyword.trim() : null;
        String cleanStatus = (status != null && !status.trim().isBlank()) ? status.trim() : null;

        Page<Post> page = postRepository.searchForAdmin(ownerId, hostelId, cleanStatus, cleanKeyword, pageable);
        Map<Long, String> coverImages = coverImagesByRoomId(page.getContent());

        List<AdminPostResponse> items = page.getContent().stream()
                .map(post -> postMapper.toAdminResponse(
                        post,
                        coverImages.get(post.getRoom().getId()),
                        roomImages(post.getRoom().getId())))
                .toList();

        return new PageResponse<>(
                items,
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages());
    }

    @Override
    @Transactional
    public AdminPostResponse updateAdminPostStatus(Long postId, AdminPostStatusRequest request) {
        Post post = postRepository.findById(postId)
                .orElseThrow(() -> new AppException(ErrorCode.POST_NOT_FOUND,
                        "Không tìm thấy tin đăng.", HttpStatus.NOT_FOUND));

        String newStatus = request != null ? request.status() : null;
        if (newStatus == null || (!PostStatus.PUBLISHED.equals(newStatus)
                && !PostStatus.HIDDEN.equals(newStatus)
                && !PostStatus.REJECTED.equals(newStatus)
                && !PostStatus.PENDING_REVIEW.equals(newStatus))) {
            throw new AppException(ErrorCode.VALIDATION_FAILED,
                    "Trạng thái chỉ nhận giá trị PUBLISHED, HIDDEN, REJECTED hoặc PENDING_REVIEW",
                    HttpStatus.BAD_REQUEST);
        }

        Room room = post.getRoom();
        if (PostStatus.PUBLISHED.equals(newStatus) && !PostStatus.PUBLISHED.equals(post.getStatus())) {
            List<Post> otherActivePosts = postRepository
                    .findByRoom_IdInOrderByCreatedAtDescIdDesc(List.of(room.getId())).stream()
                    .filter(p -> !p.getId().equals(postId) && PostStatus.ACTIVE_STATUSES.contains(p.getStatus()))
                    .toList();
            if (!otherActivePosts.isEmpty()) {
                throw new AppException(ErrorCode.POST_ALREADY_EXISTS,
                        "Phòng này đã có một tin đăng khác đang hoạt động.",
                        HttpStatus.CONFLICT);
            }
        }

        post.setStatus(newStatus);
        post.setUpdatedAt(LocalDateTime.now());
        Post saved = postRepository.saveAndFlush(post);
        aiSearchIndexPublisher.postChanged(saved.getId());

        String coverImage = coverImagesByRoomId(List.of(saved)).get(room.getId());
        return postMapper.toAdminResponse(saved, coverImage, roomImages(room.getId()));
    }

    @Override
    @Transactional
    public AdminPostResponse approvePost(Long postId) {
        return updateAdminPostStatus(postId, new AdminPostStatusRequest(PostStatus.PUBLISHED));
    }

    @Override
    @Transactional
    public AdminPostResponse rejectPost(Long postId) {
        return updateAdminPostStatus(postId, new AdminPostStatusRequest(PostStatus.REJECTED));
    }

    @Override
    @Transactional(readOnly = true)
    public List<OwnerOptionResponse> getAdminPostOwners() {
        if (userRepository == null) {
            return List.of();
        }
        List<User> owners = userRepository.findByAccount_RoleOrderByFullNameAsc("OWNER");
        return owners.stream()
                .map(owner -> new OwnerOptionResponse(
                        owner.getId(),
                        owner.getFullName(),
                        owner.getPhone(),
                        owner.getEmail(),
                        owner.getAvatarUrl(),
                        postRepository.countByRoom_Hostel_Owner_Id(owner.getId())))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<HostelOptionResponse> getAdminPostHostels(Long ownerId) {
        if (hostelRepository == null) {
            return List.of();
        }
        List<Hostel> hostels = (ownerId != null)
                ? hostelRepository.findByOwner_IdOrderByNameAsc(ownerId)
                : hostelRepository.findAllByOrderByNameAsc();
        return hostels.stream()
                .map(hostel -> new HostelOptionResponse(
                        hostel.getId(),
                        hostel.getOwner() != null ? hostel.getOwner().getId() : null,
                        hostel.getName(),
                        hostel.getAddress(),
                        hostel.getWard(),
                        hostel.getProvince()))
                .toList();
    }
}
