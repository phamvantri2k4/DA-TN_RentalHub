package rentalhub_be.services.impl;

import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rentalhub_be.common.constant.HostelStatus;
import rentalhub_be.common.constant.PostStatus;
import rentalhub_be.common.constant.RentalContractStatus;
import rentalhub_be.common.constant.RoomStatus;
import rentalhub_be.common.constant.RoomTenantAssignmentStatus;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.common.specification.FilterCriteria;
import rentalhub_be.common.specification.GenericSortBuilder;
import rentalhub_be.common.specification.GenericSpecification;
import rentalhub_be.common.specification.SearchRequest;
import rentalhub_be.common.util.PageRequestUtils;
import rentalhub_be.dto.rooms.AssignTenantRequest;
import rentalhub_be.dto.rooms.CreateRoomRequest;
import rentalhub_be.dto.rooms.RoomResponse;
import rentalhub_be.dto.rooms.RoomSearchResponse;
import rentalhub_be.dto.rooms.RoomTenantResponse;
import rentalhub_be.dto.rooms.UpdateRoomRequest;
import rentalhub_be.dto.rooms.UpdateRoomStatusRequest;
import rentalhub_be.entities.Hostel;
import rentalhub_be.entities.Post;
import rentalhub_be.entities.RentalContract;
import rentalhub_be.entities.Room;
import rentalhub_be.entities.RoomImage;
import rentalhub_be.entities.RoomTenantAssignment;
import rentalhub_be.entities.User;
import rentalhub_be.mapper.RoomMapper;
import rentalhub_be.repository.HostelRepository;
import rentalhub_be.repository.PostRepository;
import rentalhub_be.repository.RentalContractRepository;
import rentalhub_be.repository.RoomImageRepository;
import rentalhub_be.repository.RoomRepository;
import rentalhub_be.repository.RoomTenantAssignmentRepository;
import rentalhub_be.services.RoomImageStorageService;
import rentalhub_be.services.RoomService;

@Service
public class RoomServiceImpl implements RoomService {

    private static final String KEYWORD_FIELD = "keyword";
    private static final int PUBLIC_PAGE_SIZE = 9;
    private static final int HOSTEL_PAGE_SIZE = 12;
    private static final List<String> CURRENT_TENANT_CONTRACT_STATUSES = List.of(
            RentalContractStatus.ACTIVE,
            RentalContractStatus.PENDING_SIGNATURE,
            RentalContractStatus.DRAFT);

    private final RoomRepository roomRepository;
    private final HostelRepository hostelRepository;
    private final RoomMapper roomMapper;
    private final RoomImageRepository roomImageRepository;
    private final RoomImageStorageService roomImageStorageService;
    private final PostRepository postRepository;
    private final RentalContractRepository rentalContractRepository;
    private final RoomTenantAssignmentRepository roomTenantAssignmentRepository;

    public RoomServiceImpl(RoomRepository roomRepository, HostelRepository hostelRepository,
            RoomMapper roomMapper, RoomImageRepository roomImageRepository,
            RoomImageStorageService roomImageStorageService, PostRepository postRepository,
            RentalContractRepository rentalContractRepository,
            RoomTenantAssignmentRepository roomTenantAssignmentRepository) {
        this.roomRepository = roomRepository;
        this.hostelRepository = hostelRepository;
        this.roomMapper = roomMapper;
        this.roomImageRepository = roomImageRepository;
        this.roomImageStorageService = roomImageStorageService;
        this.postRepository = postRepository;
        this.rentalContractRepository = rentalContractRepository;
        this.roomTenantAssignmentRepository = roomTenantAssignmentRepository;
    }

    @Override
    @Transactional
    public RoomResponse createRoom(Long ownerId, CreateRoomRequest request) {
        Hostel hostel = getOwnedHostel(ownerId, request.hostelId(),
                "Bạn không có quyền tạo phòng trong nhà trọ này.");

        if (roomRepository.existsByHostel_IdAndName(hostel.getId(), request.name())) {
            throw new AppException(ErrorCode.ROOM_NAME_EXISTS,
                    "Tên phòng đã tồn tại trong nhà trọ này.", HttpStatus.CONFLICT);
        }

        Room room = new Room();
        room.setHostel(hostel);
        room.setName(request.name());
        room.setDescription(request.description());
        room.setPrice(request.price());
        room.setDeposit(request.deposit());
        room.setArea(request.area());
        room.setStatus(RoomStatus.AVAILABLE);

        try {
            return roomMapper.toResponse(roomRepository.saveAndFlush(room));
        } catch (DataIntegrityViolationException exception) {
            throw new AppException(ErrorCode.ROOM_NAME_EXISTS,
                    "Tên phòng đã tồn tại trong nhà trọ này.", HttpStatus.CONFLICT);
        }
    }

    @Override
    @Transactional
    public RoomResponse updateRoom(Long ownerId, Long roomId, UpdateRoomRequest request) {
        Room room = getOwnedRoom(ownerId, roomId, "Bạn không có quyền cập nhật phòng này.");

        if (roomRepository.existsByHostel_IdAndNameAndIdNot(
                room.getHostel().getId(), request.name(), roomId)) {
            throw new AppException(ErrorCode.ROOM_NAME_EXISTS,
                    "Tên phòng đã tồn tại trong nhà trọ này.", HttpStatus.CONFLICT);
        }

        room.setName(request.name());
        room.setDescription(request.description());
        room.setPrice(request.price());
        room.setDeposit(request.deposit());
        room.setArea(request.area());
        room.setUpdatedAt(LocalDateTime.now());

        try {
            return roomMapper.toResponse(roomRepository.saveAndFlush(room));
        } catch (DataIntegrityViolationException exception) {
            throw new AppException(ErrorCode.ROOM_NAME_EXISTS,
                    "Tên phòng đã tồn tại trong nhà trọ này.", HttpStatus.CONFLICT);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public RoomResponse getMyRoom(Long ownerId, Long roomId) {
        return roomMapper.toResponse(
                getOwnedRoom(ownerId, roomId, "Bạn không có quyền xem phòng này."));
    }

    @Override
    @Transactional(readOnly = true)
    public List<RoomResponse> getMyHostelRooms(Long ownerId, Long hostelId) {
        getOwnedHostel(ownerId, hostelId, "Bạn không có quyền xem phòng của nhà trọ này.");

        return roomRepository.findByHostel_IdOrderByCreatedAtAscIdAsc(hostelId).stream()
                .map(roomMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public void deleteRoom(Long ownerId, Long roomId) {
        Room room = getOwnedRoom(ownerId, roomId, "Bạn không có quyền xoá phòng này.");
        List<RoomImage> images = roomImageRepository.findByRoom_IdOrderBySortOrderAscIdAsc(roomId);

        try {
            roomRepository.delete(room);
            roomRepository.flush();
        } catch (DataIntegrityViolationException exception) {
            throw new AppException(ErrorCode.ROOM_DELETE_CONFLICT,
                    "Không thể xoá phòng đang có bài đăng, yêu cầu thuê hoặc hợp đồng thuê liên quan. Hãy xử lý trước khi xoá.",
                    HttpStatus.CONFLICT);
        }

        images.forEach(image -> roomImageStorageService.delete(image.getDeleteUrl()));
    }

    @Override
    @Transactional
    public RoomResponse updateRoomStatus(Long ownerId, Long roomId, UpdateRoomStatusRequest request) {
        Room room = getOwnedRoom(ownerId, roomId, "Bạn không có quyền thay đổi trạng thái phòng này.");

        String status = request.status();
        if (!RoomStatus.AVAILABLE.equals(status)
                && !RoomStatus.RENTED.equals(status)
                && !RoomStatus.UNAVAILABLE.equals(status)) {
            throw new AppException(ErrorCode.VALIDATION_FAILED,
                    "Trạng thái chỉ nhận giá trị AVAILABLE, RENTED hoặc UNAVAILABLE",
                    HttpStatus.BAD_REQUEST);
        }

        if (status.equals(room.getStatus())) {
            return roomMapper.toResponse(room);
        }

        if (roomRepository.countActiveContractsByRoomId(roomId) > 0) {
            throw new AppException(ErrorCode.ROOM_STATUS_UPDATE_CONFLICT,
                    "Phòng đang có hợp đồng thuê hiệu lực. Vui lòng kết thúc hợp đồng trước khi đổi trạng thái.",
                    HttpStatus.CONFLICT);
        }

        room.setStatus(status);
        room.setUpdatedAt(LocalDateTime.now());
        Room savedRoom = roomRepository.saveAndFlush(room);
        syncPostWithRoomStatus(roomId, status);
        return roomMapper.toResponse(savedRoom);
    }

    @Override
    @Transactional(readOnly = true)
    public RoomTenantResponse getRoomTenant(Long ownerId, Long roomId) {
        getOwnedRoom(ownerId, roomId,
                "Bạn không có quyền xem người thuê của phòng này.");

        // Người thuê chính lấy từ hợp đồng hiện tại của phòng (ACTIVE > PENDING_SIGNATURE > DRAFT).
        List<RentalContract> contracts = rentalContractRepository
                .findByRoom_IdAndStatusInOrderByCreatedAtDescIdDesc(
                        roomId, CURRENT_TENANT_CONTRACT_STATUSES);
        RoomTenantResponse.Tenant primaryTenant = null;
        for (String status : CURRENT_TENANT_CONTRACT_STATUSES) {
            for (RentalContract contract : contracts) {
                if (status.equals(contract.getStatus())) {
                    primaryTenant = toRoomTenantResponse(contract);
                    break;
                }
            }
            if (primaryTenant != null) {
                break;
            }
        }

        // Người ở chung do chủ trọ nhập tay (không có tài khoản trên hệ thống).
        List<RoomTenantResponse.Tenant> coTenants = roomTenantAssignmentRepository
                .findByRoom_IdAndStatusOrderByCreatedAtAscIdAsc(
                        roomId, RoomTenantAssignmentStatus.ACTIVE).stream()
                .map(this::toRoomTenantResponse)
                .toList();
        if (primaryTenant == null && coTenants.isEmpty()) {
            return null;
        }

        return new RoomTenantResponse(
                primaryTenant, coTenants);
    }

    @Override
    @Transactional
    public RoomTenantResponse assignTenant(Long ownerId, Long roomId, AssignTenantRequest request) {
        Room room = getOwnedRoom(ownerId, roomId,
                "Bạn không có quyền thêm người ở chung cho phòng này.");

        // Người ở chung chỉ thêm được khi phòng đang có người thuê chính từ hợp đồng.
        if (findCurrentContract(roomId) == null) {
            throw new AppException(ErrorCode.ROOM_TENANT_NO_PRIMARY_TENANT,
                    "Phòng chưa có người thuê. Chỉ có thể thêm người ở chung khi phòng đang có hợp đồng thuê.",
                    HttpStatus.CONFLICT);
        }

        LocalDateTime now = LocalDateTime.now();
        RoomTenantAssignment assignment = new RoomTenantAssignment();
        assignment.setRoom(room);
        assignment.setOwner(room.getHostel().getOwner());
        assignment.setFullName(request.fullName());
        assignment.setPhone(request.phone());
        assignment.setEmail(request.email());
        assignment.setNote(request.note());
        assignment.setStartDate(now);
        assignment.setStatus(RoomTenantAssignmentStatus.ACTIVE);
        RoomTenantAssignment saved = roomTenantAssignmentRepository.saveAndFlush(assignment);

        // Trả về người ở chung vừa thêm; client refetch để có danh sách đầy đủ.
        return new RoomTenantResponse(null, List.of(toRoomTenantResponse(saved)));
    }
    @Override
    @Transactional
    public void removeTenant(Long ownerId, Long roomId, Long tenantAssignmentId) {
        getOwnedRoom(ownerId, roomId,
                "Bạn không có quyền xóa người ở chung của phòng này.");

        RoomTenantAssignment assignment = roomTenantAssignmentRepository
                .findById(tenantAssignmentId)
                .filter(item -> roomId.equals(item.getRoom().getId()))
                .orElseThrow(() -> new AppException(ErrorCode.ROOM_TENANT_NOT_FOUND,
                        "Không tìm thấy người ở chung của phòng này.",
                        HttpStatus.NOT_FOUND));

        LocalDateTime now = LocalDateTime.now();
        assignment.setStatus(RoomTenantAssignmentStatus.ENDED);
        assignment.setEndedAt(now);
        assignment.setUpdatedAt(now);
        roomTenantAssignmentRepository.saveAndFlush(assignment);
    }

    /** Hợp đồng hiện tại của phòng theo thứ tự ưu tiên ACTIVE, PENDING_SIGNATURE, DRAFT. */
    private RentalContract findCurrentContract(Long roomId) {
        List<RentalContract> contracts = rentalContractRepository
                .findByRoom_IdAndStatusInOrderByCreatedAtDescIdDesc(
                        roomId, CURRENT_TENANT_CONTRACT_STATUSES);
        for (String status : CURRENT_TENANT_CONTRACT_STATUSES) {
            for (RentalContract contract : contracts) {
                if (status.equals(contract.getStatus())) {
                    return contract;
                }
            }
        }
        return null;
    }

    private RoomTenantResponse.Tenant toRoomTenantResponse(RentalContract contract) {
        User renter = contract.getRenter();
        return new RoomTenantResponse.Tenant(
                contract.getId(),
                contract.getRentalRequest().getId(),
                renter.getId(),
                null,
                renter.getFullName(),
                renter.getPhone(),
                renter.getEmail(),
                renter.getAvatarUrl(),
                contract.getStatus(),
                RoomTenantResponse.SOURCE_CONTRACT,
                null,
                contract.getStartDate(),
                contract.getEndDate(),
                contract.getMonthlyPrice(),
                contract.getDeposit(),
                contract.getPaymentDueDay());
    }

    /** Người ở chung nhập trực tiếp không có hợp đồng; trạng thái hiển thị như đang ACTIVE. */
    private RoomTenantResponse.Tenant toRoomTenantResponse(RoomTenantAssignment assignment) {
        return new RoomTenantResponse.Tenant(
                null,
                null,
                null,
                assignment.getId(),
                assignment.getFullName(),
                assignment.getPhone(),
                assignment.getEmail(),
                null,
                RentalContractStatus.ACTIVE,
                RoomTenantResponse.SOURCE_MANUAL,
                assignment.getNote(),
                assignment.getStartDate(),
                null,
                assignment.getMonthlyPrice(),
                assignment.getDeposit(),
                assignment.getPaymentDueDay());
    }

    @Override
    @Transactional(readOnly = true)
    public Room getOwnedRoom(Long ownerId, Long roomId, String forbiddenMessage) {
        Room room = roomRepository.findById(roomId)
                .orElseThrow(() -> new AppException(ErrorCode.ROOM_NOT_FOUND,
                        "Không tìm thấy phòng.", HttpStatus.NOT_FOUND));

        Hostel hostel = room.getHostel();
        if (hostel == null || hostel.getOwner() == null || !ownerId.equals(hostel.getOwner().getId())) {
            throw new AppException(ErrorCode.AUTH_FORBIDDEN, forbiddenMessage, HttpStatus.FORBIDDEN);
        }

        return room;
    }

    private Hostel getOwnedHostel(Long ownerId, Long hostelId, String forbiddenMessage) {
        Hostel hostel = hostelRepository.findById(hostelId)
                .orElseThrow(() -> new AppException(ErrorCode.HOSTEL_NOT_FOUND,
                        "Không tìm thấy nhà trọ.", HttpStatus.NOT_FOUND));

        if (hostel.getOwner() == null || !ownerId.equals(hostel.getOwner().getId())) {
            throw new AppException(ErrorCode.AUTH_FORBIDDEN, forbiddenMessage, HttpStatus.FORBIDDEN);
        }

        return hostel;
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<RoomSearchResponse> searchRooms(SearchRequest request, Pageable pageable) {
        Page<Room> rooms = findRoomPage(publicSearchSpecification(), request, pageable,
                PUBLIC_PAGE_SIZE, true);

        return PageResponse.of(rooms.map(roomMapper::toSearchResponse));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<RoomResponse> searchHostelRooms(Long ownerId, Long hostelId, SearchRequest request,
            Pageable pageable) {
        getOwnedHostel(ownerId, hostelId, "Bạn không có quyền xem phòng của nhà trọ này.");

        Page<Room> rooms = findRoomPage(hostelScopeSpecification(hostelId), request, pageable,
                HOSTEL_PAGE_SIZE, false);

        return PageResponse.of(rooms.map(roomMapper::toResponse));
    }

    /** Dùng chung pipeline lọc/sắp xếp/phân trang cho cả tìm kiếm công khai và theo nhà trọ. */
    private Page<Room> findRoomPage(Specification<Room> scope, SearchRequest request, Pageable pageable,
            int defaultPageSize, boolean includeHostelFields) {
        Pageable basePageable = PageRequestUtils.sanitize(pageable, defaultPageSize);

        List<FilterCriteria> filters = request.getFilters();
        List<FilterCriteria> genericFilters = filters == null ? null : filters.stream()
                .filter(filter -> !KEYWORD_FIELD.equals(filter.getField()))
                .toList();

        Specification<Room> spec = scope
                .and(new GenericSpecification<Room>(genericFilters))
                .and(keywordSpecification(filters, includeHostelFields));
        Pageable sortedPageable = GenericSortBuilder.applySorts(request.getSorts(), basePageable);

        return roomRepository.findAll(spec, sortedPageable);
    }

    /** Giới hạn danh sách phòng trong một nhà trọ đã được kiểm tra quyền sở hữu. */
    private Specification<Room> hostelScopeSpecification(Long hostelId) {
        return (root, query, builder) -> builder.equal(root.get("hostel").get("id"), hostelId);
    }

    /** Chỉ phòng đang trống trong nhà trọ hoạt động và có tin đăng đã công khai mới được tìm thấy. */
    private Specification<Room> publicSearchSpecification() {
        return (root, query, builder) -> {
            Subquery<Long> publishedPost = query.subquery(Long.class);
            Root<Post> post = publishedPost.from(Post.class);
            publishedPost.select(post.get("id"))
                    .where(
                            builder.equal(post.get("room").get("id"), root.get("id")),
                            builder.equal(post.get("status"), PostStatus.PUBLISHED));

            return builder.and(
                    builder.equal(root.get("status"), RoomStatus.AVAILABLE),
                    builder.equal(root.get("hostel").get("status"), HostelStatus.ACTIVE),
                    builder.exists(publishedPost));
        };
    }

    private Specification<Room> keywordSpecification(List<FilterCriteria> filters, boolean includeHostelFields) {
        return (root, query, builder) -> {
            if (filters == null) {
                return builder.conjunction();
            }

            String keyword = null;
            for (FilterCriteria filter : filters) {
                if (!KEYWORD_FIELD.equals(filter.getField()) || filter.getValue() == null) {
                    continue;
                }
                String candidate = PageRequestUtils.normalizeKeyword(String.valueOf(filter.getValue()));
                if (!candidate.isEmpty()) {
                    keyword = candidate.toLowerCase(Locale.ROOT);
                    break;
                }
            }
            if (keyword == null) {
                return builder.conjunction();
            }

            String pattern = "%" + PageRequestUtils.escapeLikePattern(keyword) + "%";
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(builder.like(builder.lower(root.get("name")), pattern, '!'));
            predicates.add(builder.like(builder.lower(root.get("description")), pattern, '!'));
            if (includeHostelFields) {
                Join<Room, Hostel> hostel = root.join("hostel");
                predicates.add(builder.like(builder.lower(hostel.get("name")), pattern, '!'));
                predicates.add(builder.like(builder.lower(hostel.get("address")), pattern, '!'));
                predicates.add(builder.like(builder.lower(hostel.get("ward")), pattern, '!'));
                predicates.add(builder.like(builder.lower(hostel.get("province")), pattern, '!'));
            }

            return builder.or(predicates.toArray(new Predicate[0]));
        };
    }

    @Override
    @Transactional(readOnly = true)
    public Room getPublicRoom(Long roomId) {
        Specification<Room> publicRoom = publicSearchSpecification()
                .and((root, query, builder) -> builder.equal(root.get("id"), roomId));

        return roomRepository.findOne(publicRoom)
                .orElseThrow(() -> new AppException(ErrorCode.ROOM_NOT_FOUND,
                        "Không tìm thấy phòng.", HttpStatus.NOT_FOUND));
    }

    /** Giữ trạng thái tin đăng khớp với trạng thái phòng khi thuê hoặc trả phòng. */
    private void syncPostWithRoomStatus(Long roomId, String roomStatus) {
        String sourceStatus;
        String targetStatus;
        if (RoomStatus.RENTED.equals(roomStatus)) {
            sourceStatus = PostStatus.PUBLISHED;
            targetStatus = PostStatus.RENTED;
        } else if (RoomStatus.AVAILABLE.equals(roomStatus)) {
            sourceStatus = PostStatus.RENTED;
            targetStatus = PostStatus.PUBLISHED;
        } else {
            return;
        }

        Post post = postRepository.findFirstByRoom_IdAndStatusInOrderByCreatedAtDescIdDesc(
                roomId, List.of(sourceStatus)).orElse(null);
        if (post == null) {
            return;
        }

        post.setStatus(targetStatus);
        post.setUpdatedAt(LocalDateTime.now());
        postRepository.saveAndFlush(post);
    }

    @Override
    @Transactional
    public void releaseRoomAfterContractCancelled(Long roomId) {
        // Còn hợp đồng khác đang hiệu lực thì phòng vẫn thuộc hợp đồng đó.
        if (roomRepository.countActiveContractsByRoomId(roomId) > 0) {
            return;
        }

        Room room = roomRepository.findById(roomId).orElse(null);
        if (room == null || !RoomStatus.RENTED.equals(room.getStatus())) {
            return;
        }

        room.setStatus(RoomStatus.AVAILABLE);
        room.setUpdatedAt(LocalDateTime.now());
        roomRepository.saveAndFlush(room);
        syncPostWithRoomStatus(roomId, RoomStatus.AVAILABLE);
    }
}
