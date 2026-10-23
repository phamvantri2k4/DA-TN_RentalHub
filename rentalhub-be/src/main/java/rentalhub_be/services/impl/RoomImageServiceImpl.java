package rentalhub_be.services.impl;

import jakarta.annotation.PreDestroy;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.dto.rooms.ReorderRoomImagesRequest;
import rentalhub_be.dto.rooms.RoomImageResponse;
import rentalhub_be.entities.Room;
import rentalhub_be.entities.RoomImage;
import rentalhub_be.mapper.RoomImageMapper;
import rentalhub_be.repository.RoomImageRepository;
import rentalhub_be.services.RoomImageService;
import rentalhub_be.services.RoomImageStorageService;
import rentalhub_be.services.RoomService;

@Service
public class RoomImageServiceImpl implements RoomImageService {

    static final int MAX_IMAGES_PER_ROOM = 10;
    private static final int REORDER_TEMP_OFFSET = 1000;
    private static final int UPLOAD_CONCURRENCY = 4;

    private final RoomService roomService;
    private final RoomImageRepository roomImageRepository;
    private final RoomImageMapper roomImageMapper;
    private final RoomImageStorageService roomImageStorageService;
    private final ExecutorService uploadExecutor = Executors.newFixedThreadPool(
            UPLOAD_CONCURRENCY,
            runnable -> {
                Thread thread = new Thread(runnable, "room-image-upload");
                thread.setDaemon(true);
                return thread;
            });

    public RoomImageServiceImpl(RoomService roomService, RoomImageRepository roomImageRepository,
            RoomImageMapper roomImageMapper, RoomImageStorageService roomImageStorageService) {
        this.roomService = roomService;
        this.roomImageRepository = roomImageRepository;
        this.roomImageMapper = roomImageMapper;
        this.roomImageStorageService = roomImageStorageService;
    }

    @Override
    @Transactional(readOnly = true)
    public List<RoomImageResponse> getRoomImages(Long ownerId, Long roomId) {
        roomService.getOwnedRoom(ownerId, roomId, "Bạn không có quyền xem ảnh phòng này.");
        return roomImageRepository.findByRoom_IdOrderBySortOrderAscIdAsc(roomId).stream()
                .map(roomImageMapper::toResponse)
                .toList();
    }

    @Override
    public List<RoomImageResponse> uploadRoomImages(Long ownerId, Long roomId,
            List<MultipartFile> files) {
        Room room = roomService.getOwnedRoom(ownerId, roomId,
                "Bạn không có quyền thêm ảnh cho phòng này.");

        List<MultipartFile> uploads = files == null
                ? List.of()
                : files.stream().filter(Objects::nonNull).toList();
        if (uploads.isEmpty()) {
            throw fileEmpty();
        }
        ensureBatchCapacity(roomId, uploads.size());

        List<RoomImageStorageService.StoredImage> uploaded = new ArrayList<>(uploads.size());
        List<CompletableFuture<RoomImageStorageService.StoredImage>> pendingUploads =
                new ArrayList<>(uploads.size());
        List<RoomImage> saved;
        try {
            // Tải song song nhiều ảnh lên ImgBB để giảm thời gian chờ, nhưng vẫn giữ
            // đúng thứ tự ảnh người dùng đã chọn khi lưu sortOrder.
            for (MultipartFile file : uploads) {
                pendingUploads.add(CompletableFuture.supplyAsync(
                        () -> roomImageStorageService.upload(roomId, file), uploadExecutor));
            }
            CompletableFuture.allOf(pendingUploads.toArray(CompletableFuture[]::new))
                    .handle((ignored, error) -> error)
                    .join();
            for (CompletableFuture<RoomImageStorageService.StoredImage> future : pendingUploads) {
                uploaded.add(joinUpload(future));
            }
            ensureBatchCapacity(roomId, uploads.size());

            Integer maxSortOrder = roomImageRepository.findMaxSortOrderByRoomId(roomId);
            int startSortOrder = maxSortOrder == null ? 0 : maxSortOrder + 1;

            List<RoomImage> images = new ArrayList<>(uploaded.size());
            for (int index = 0; index < uploaded.size(); index++) {
                RoomImageStorageService.StoredImage stored = uploaded.get(index);
                RoomImage image = new RoomImage();
                image.setRoom(room);
                image.setImageUrl(stored.url());
                image.setDeleteUrl(stored.deleteUrl());
                image.setSortOrder(startSortOrder + index);
                images.add(image);
            }

            saved = roomImageRepository.saveAllAndFlush(images);
        } catch (DataIntegrityViolationException exception) {
            cleanupRemoteImages(uploaded);
            throw limitReached();
        } catch (RuntimeException exception) {
            collectSuccessfulUploads(pendingUploads, uploaded);
            cleanupRemoteImages(uploaded);
            throw exception;
        }

        return saved.stream()
                .sorted((left, right) -> {
                    int bySortOrder = Integer.compare(left.getSortOrder(), right.getSortOrder());
                    return bySortOrder != 0 ? bySortOrder : Long.compare(left.getId(), right.getId());
                })
                .map(roomImageMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public void deleteRoomImage(Long ownerId, Long roomId, Long imageId) {
        roomService.getOwnedRoom(ownerId, roomId, "Bạn không có quyền xoá ảnh phòng này.");
        RoomImage image = roomImageRepository.findByIdAndRoom_Id(imageId, roomId)
                .orElseThrow(this::imageNotFound);

        String deleteUrl = image.getDeleteUrl();
        roomImageRepository.delete(image);
        roomImageRepository.flush();
        roomImageStorageService.delete(deleteUrl);
    }

    @Override
    @Transactional
    public List<RoomImageResponse> reorderRoomImages(Long ownerId, Long roomId,
            ReorderRoomImagesRequest request) {
        roomService.getOwnedRoom(ownerId, roomId,
                "Bạn không có quyền sắp xếp ảnh phòng này.");

        List<Long> requestedIds = request == null ? null : request.imageIds();
        if (requestedIds == null || requestedIds.isEmpty()) {
            throw orderInvalid();
        }

        List<RoomImage> images = roomImageRepository.findByRoom_IdOrderBySortOrderAscIdAsc(roomId);
        Set<Long> existingIds = images.stream().map(RoomImage::getId).collect(Collectors.toSet());
        Set<Long> uniqueRequestedIds = new HashSet<>(requestedIds);
        if (existingIds.size() != images.size()
                || uniqueRequestedIds.size() != requestedIds.size()
                || !existingIds.equals(uniqueRequestedIds)) {
            throw orderInvalid();
        }

        for (int index = 0; index < images.size(); index++) {
            images.get(index).setSortOrder(REORDER_TEMP_OFFSET + index);
        }
        roomImageRepository.saveAll(images);
        roomImageRepository.flush();

        Map<Long, RoomImage> imagesById = images.stream()
                .collect(Collectors.toMap(RoomImage::getId, Function.identity()));
        for (int index = 0; index < requestedIds.size(); index++) {
            imagesById.get(requestedIds.get(index)).setSortOrder(index);
        }
        roomImageRepository.saveAll(images);
        roomImageRepository.flush();

        return images.stream()
                .sorted((left, right) -> Integer.compare(left.getSortOrder(), right.getSortOrder()))
                .map(roomImageMapper::toResponse)
                .toList();
    }

    private RoomImageStorageService.StoredImage joinUpload(
            CompletableFuture<RoomImageStorageService.StoredImage> future) {
        try {
            return future.join();
        } catch (CompletionException exception) {
            Throwable cause = exception.getCause();
            if (cause instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            if (cause instanceof Error error) {
                throw error;
            }
            throw exception;
        }
    }

    private void collectSuccessfulUploads(
            List<CompletableFuture<RoomImageStorageService.StoredImage>> pendingUploads,
            List<RoomImageStorageService.StoredImage> uploaded) {
        // Đợi mọi tác vụ kết thúc trước khi dọn ảnh đã tải thành công, tránh để lọt ảnh trên ImgBB.
        CompletableFuture.allOf(pendingUploads.toArray(CompletableFuture[]::new))
                .handle((ignored, error) -> error)
                .join();

        for (CompletableFuture<RoomImageStorageService.StoredImage> future : pendingUploads) {
            if (!future.isDone() || future.isCompletedExceptionally() || future.isCancelled()) {
                continue;
            }
            try {
                RoomImageStorageService.StoredImage image = future.join();
                if (image != null && !uploaded.contains(image)) {
                    uploaded.add(image);
                }
            } catch (CompletionException ignored) {
                // Ảnh lỗi không có tài nguyên trên ImgBB để dọn dẹp.
            }
        }
    }

    @PreDestroy
    void shutdownUploadExecutor() {
        uploadExecutor.shutdownNow();
    }

    private void ensureBatchCapacity(Long roomId, int incoming) {
        long current = roomImageRepository.countByRoom_Id(roomId);
        if (current + incoming > MAX_IMAGES_PER_ROOM) {
            throw limitReached();
        }
    }

    private void cleanupRemoteImages(List<RoomImageStorageService.StoredImage> uploaded) {
        uploaded.forEach(image -> roomImageStorageService.delete(image.deleteUrl()));
    }

    private AppException fileEmpty() {
        return new AppException(ErrorCode.ROOM_IMAGE_FILE_EMPTY,
                "Vui lòng chọn ít nhất một ảnh để tải lên.", HttpStatus.BAD_REQUEST);
    }

    private AppException limitReached() {
        return new AppException(ErrorCode.ROOM_IMAGE_LIMIT_REACHED,
                "Phòng đã có tối đa " + MAX_IMAGES_PER_ROOM
                        + " ảnh. Vui lòng xoá bớt ảnh trước khi thêm.",
                HttpStatus.CONFLICT);
    }

    private AppException orderInvalid() {
        return new AppException(ErrorCode.ROOM_IMAGE_ORDER_INVALID,
                "Thứ tự ảnh không hợp lệ. Vui lòng tải lại danh sách ảnh.",
                HttpStatus.BAD_REQUEST);
    }

    private AppException imageNotFound() {
        return new AppException(ErrorCode.ROOM_IMAGE_NOT_FOUND,
                "Không tìm thấy ảnh của phòng.", HttpStatus.NOT_FOUND);
    }
}
