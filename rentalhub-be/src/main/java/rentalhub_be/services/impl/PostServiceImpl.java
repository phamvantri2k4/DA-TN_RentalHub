package rentalhub_be.services.impl;

import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rentalhub_be.common.constant.PostStatus;
import rentalhub_be.common.constant.RoomStatus;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.dto.posts.CreatePostRequest;
import rentalhub_be.dto.posts.PostResponse;
import rentalhub_be.entities.Post;
import rentalhub_be.entities.Room;
import rentalhub_be.mapper.PostMapper;
import rentalhub_be.repository.PostRepository;
import rentalhub_be.services.PostService;
import rentalhub_be.services.RoomService;

@Service
public class PostServiceImpl implements PostService {

    private final PostRepository postRepository;
    private final RoomService roomService;
    private final PostMapper postMapper;

    public PostServiceImpl(PostRepository postRepository, RoomService roomService,
            PostMapper postMapper) {
        this.postRepository = postRepository;
        this.roomService = roomService;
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
}
