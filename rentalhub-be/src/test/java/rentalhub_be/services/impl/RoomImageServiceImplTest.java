package rentalhub_be.services.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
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
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;
import rentalhub_be.common.constant.HostelStatus;
import rentalhub_be.common.constant.RoomStatus;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.dto.rooms.ReorderRoomImagesRequest;
import rentalhub_be.dto.rooms.RoomImageResponse;
import rentalhub_be.entities.Hostel;
import rentalhub_be.entities.Room;
import rentalhub_be.entities.RoomImage;
import rentalhub_be.entities.User;
import rentalhub_be.mapper.RoomImageMapper;
import rentalhub_be.repository.RoomImageRepository;
import rentalhub_be.services.RoomImageStorageService;
import rentalhub_be.services.RoomService;

class RoomImageServiceImplTest {

    private static final Long OWNER_ID = 1L;
    private static final Long ROOM_ID = 9L;
    private static final Long IMAGE_ID = 21L;
    private static final String IMAGE_URL = "https://i.ibb.co/room.jpg";
    private static final String DELETE_URL = "https://ibb.co/delete/room";
    private static final String SECOND_IMAGE_URL = "https://i.ibb.co/room-2.jpg";
    private static final String SECOND_DELETE_URL = "https://ibb.co/delete/room-2";

    private RoomService roomService;
    private RoomImageRepository roomImageRepository;
    private RoomImageStorageService roomImageStorageService;
    private RoomImageServiceImpl roomImageService;
    private Room room;
    private MultipartFile file;
    private MultipartFile secondFile;

    @BeforeEach
    void setUp() {
        roomService = mock(RoomService.class);
        roomImageRepository = mock(RoomImageRepository.class);
        roomImageStorageService = mock(RoomImageStorageService.class);
        roomImageService = new RoomImageServiceImpl(roomService, roomImageRepository,
                new RoomImageMapper(), roomImageStorageService);

        room = room();
        file = new MockMultipartFile("files", "room.png", "image/png", new byte[] { 1, 2, 3 });
        secondFile = new MockMultipartFile("files", "room-2.png", "image/png", new byte[] { 4, 5, 6 });

        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), anyString())).thenReturn(room);
        when(roomImageRepository.countByRoom_Id(ROOM_ID)).thenReturn(0L);
        when(roomImageRepository.findMaxSortOrderByRoomId(ROOM_ID)).thenReturn(null);
        when(roomImageRepository.saveAllAndFlush(anyList())).thenAnswer(invocation -> {
            List<RoomImage> saved = invocation.getArgument(0);
            for (int index = 0; index < saved.size(); index++) {
                saved.get(index).setId(IMAGE_ID + index);
                saved.get(index).setCreatedAt(LocalDateTime.now());
            }
            return saved;
        });
        when(roomImageStorageService.upload(eq(ROOM_ID), same(file)))
                .thenReturn(new RoomImageStorageService.StoredImage(IMAGE_URL, DELETE_URL));
        when(roomImageStorageService.upload(eq(ROOM_ID), same(secondFile)))
                .thenReturn(new RoomImageStorageService.StoredImage(SECOND_IMAGE_URL, SECOND_DELETE_URL));
    }

    @Test
    void getRoomImages_returnsOrderedImagesForOwnedRoom() {
        RoomImage first = image(1L, 0);
        RoomImage second = image(2L, 1);
        when(roomImageRepository.findByRoom_IdOrderBySortOrderAscIdAsc(ROOM_ID))
                .thenReturn(List.of(first, second));

        List<RoomImageResponse> result = roomImageService.getRoomImages(OWNER_ID, ROOM_ID);

        assertEquals(2, result.size());
        assertEquals(1L, result.get(0).id());
        assertEquals(0, result.get(0).sortOrder());
        assertEquals(IMAGE_URL, result.get(0).imageUrl());
        assertEquals(ROOM_ID, result.get(0).roomId());
        assertEquals(2L, result.get(1).id());
        verify(roomService).getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), anyString());
    }

    @Test
    void getRoomImages_rejectsOtherOwner() {
        when(roomService.getOwnedRoom(eq(OWNER_ID), eq(ROOM_ID), anyString()))
                .thenThrow(new AppException(ErrorCode.AUTH_FORBIDDEN,
                        "Bạn không có quyền xem ảnh phòng này.", HttpStatus.FORBIDDEN));

        AppException exception = assertThrows(AppException.class,
                () -> roomImageService.getRoomImages(OWNER_ID, ROOM_ID));

        assertEquals(ErrorCode.AUTH_FORBIDDEN, exception.getErrorCode());
        assertEquals(HttpStatus.FORBIDDEN, exception.getHttpStatus());
        verifyNoInteractions(roomImageRepository);
    }

    @Test
    void uploadRoomImages_savesUploadedImageWithNextSortOrder() {
        when(roomImageRepository.findMaxSortOrderByRoomId(ROOM_ID)).thenReturn(4);

        List<RoomImageResponse> result = roomImageService.uploadRoomImages(
                OWNER_ID, ROOM_ID, List.of(file));

        assertEquals(1, result.size());
        RoomImageResponse response = result.get(0);
        assertEquals(IMAGE_ID, response.id());
        assertEquals(ROOM_ID, response.roomId());
        assertEquals(IMAGE_URL, response.imageUrl());
        assertEquals(5, response.sortOrder());

        ArgumentCaptor<List<RoomImage>> captor = listCaptor();
        verify(roomImageRepository).saveAllAndFlush(captor.capture());
        RoomImage saved = captor.getValue().get(0);
        assertSame(room, saved.getRoom());
        assertEquals(IMAGE_URL, saved.getImageUrl());
        assertEquals(DELETE_URL, saved.getDeleteUrl());
        assertEquals(5, saved.getSortOrder());
        verify(roomImageStorageService).upload(ROOM_ID, file);
    }

    @Test
    void uploadRoomImages_savesMultipleImagesInSelectionOrder() {
        when(roomImageRepository.findMaxSortOrderByRoomId(ROOM_ID)).thenReturn(4);

        List<RoomImageResponse> result = roomImageService.uploadRoomImages(
                OWNER_ID, ROOM_ID, List.of(file, secondFile));

        assertEquals(2, result.size());
        assertEquals(IMAGE_ID, result.get(0).id());
        assertEquals(IMAGE_URL, result.get(0).imageUrl());
        assertEquals(5, result.get(0).sortOrder());
        assertEquals(IMAGE_ID + 1, result.get(1).id());
        assertEquals(SECOND_IMAGE_URL, result.get(1).imageUrl());
        assertEquals(6, result.get(1).sortOrder());

        ArgumentCaptor<List<RoomImage>> captor = listCaptor();
        verify(roomImageRepository).saveAllAndFlush(captor.capture());
        List<RoomImage> saved = captor.getValue();
        assertEquals(2, saved.size());
        assertEquals(5, saved.get(0).getSortOrder());
        assertEquals(6, saved.get(1).getSortOrder());
        assertSame(room, saved.get(0).getRoom());
        assertSame(room, saved.get(1).getRoom());
        verify(roomImageStorageService).upload(ROOM_ID, file);
        verify(roomImageStorageService).upload(ROOM_ID, secondFile);
    }

    @Test
    void uploadRoomImages_rejectsWhenBatchExceedsLimit() {
        when(roomImageRepository.countByRoom_Id(ROOM_ID))
                .thenReturn((long) RoomImageServiceImpl.MAX_IMAGES_PER_ROOM - 1);

        AppException exception = assertThrows(AppException.class,
                () -> roomImageService.uploadRoomImages(OWNER_ID, ROOM_ID, List.of(file, secondFile)));

        assertEquals(ErrorCode.ROOM_IMAGE_LIMIT_REACHED, exception.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, exception.getHttpStatus());
        verifyNoInteractions(roomImageStorageService);
        verify(roomImageRepository, never()).saveAllAndFlush(anyList());
    }

    @Test
    void uploadRoomImages_rejectsEmptyFileList() {
        AppException exception = assertThrows(AppException.class,
                () -> roomImageService.uploadRoomImages(OWNER_ID, ROOM_ID, List.of()));

        assertEquals(ErrorCode.ROOM_IMAGE_FILE_EMPTY, exception.getErrorCode());
        assertEquals(HttpStatus.BAD_REQUEST, exception.getHttpStatus());
        verifyNoInteractions(roomImageStorageService);
    }

    @Test
    void uploadRoomImages_cleansAllRemoteImagesWhenDatabaseSaveFails() {
        when(roomImageRepository.saveAllAndFlush(anyList()))
                .thenThrow(new DataIntegrityViolationException("duplicate sort order"));

        AppException exception = assertThrows(AppException.class,
                () -> roomImageService.uploadRoomImages(OWNER_ID, ROOM_ID, List.of(file, secondFile)));

        assertEquals(ErrorCode.ROOM_IMAGE_LIMIT_REACHED, exception.getErrorCode());
        verify(roomImageStorageService).delete(DELETE_URL);
        verify(roomImageStorageService).delete(SECOND_DELETE_URL);
    }

    @Test
    void deleteRoomImage_deletesOwnedImageAndRemoteFile() {
        RoomImage image = image(IMAGE_ID, 0);
        when(roomImageRepository.findByIdAndRoom_Id(IMAGE_ID, ROOM_ID))
                .thenReturn(Optional.of(image));

        roomImageService.deleteRoomImage(OWNER_ID, ROOM_ID, IMAGE_ID);

        verify(roomImageRepository).delete(image);
        verify(roomImageRepository).flush();
        verify(roomImageStorageService).delete(DELETE_URL);
    }

    @Test
    void deleteRoomImage_rejectsUnknownImage() {
        when(roomImageRepository.findByIdAndRoom_Id(IMAGE_ID, ROOM_ID))
                .thenReturn(Optional.empty());

        AppException exception = assertThrows(AppException.class,
                () -> roomImageService.deleteRoomImage(OWNER_ID, ROOM_ID, IMAGE_ID));

        assertEquals(ErrorCode.ROOM_IMAGE_NOT_FOUND, exception.getErrorCode());
        assertEquals(HttpStatus.NOT_FOUND, exception.getHttpStatus());
        verify(roomImageRepository, never()).delete(any(RoomImage.class));
        verifyNoInteractions(roomImageStorageService);
    }

    @Test
    void reorderRoomImages_updatesOrderAndReturnsRequestedSequence() {
        RoomImage first = image(1L, 0);
        RoomImage second = image(2L, 1);
        RoomImage third = image(3L, 2);
        when(roomImageRepository.findByRoom_IdOrderBySortOrderAscIdAsc(ROOM_ID))
                .thenReturn(List.of(first, second, third));
        when(roomImageRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));

        List<RoomImageResponse> result = roomImageService.reorderRoomImages(
                OWNER_ID, ROOM_ID, new ReorderRoomImagesRequest(List.of(3L, 1L, 2L)));

        assertEquals(List.of(3L, 1L, 2L), result.stream().map(RoomImageResponse::id).toList());
        assertEquals(1, first.getSortOrder());
        assertEquals(2, second.getSortOrder());
        assertEquals(0, third.getSortOrder());
        verify(roomImageRepository, times(2)).saveAll(anyList());
        verify(roomImageRepository, times(2)).flush();
    }

    @Test
    void reorderRoomImages_rejectsMissingImage() {
        RoomImage first = image(1L, 0);
        RoomImage second = image(2L, 1);
        when(roomImageRepository.findByRoom_IdOrderBySortOrderAscIdAsc(ROOM_ID))
                .thenReturn(List.of(first, second));

        AppException exception = assertThrows(AppException.class,
                () -> roomImageService.reorderRoomImages(OWNER_ID, ROOM_ID,
                        new ReorderRoomImagesRequest(List.of(1L))));

        assertEquals(ErrorCode.ROOM_IMAGE_ORDER_INVALID, exception.getErrorCode());
        assertEquals(HttpStatus.BAD_REQUEST, exception.getHttpStatus());
        verify(roomImageRepository, never()).saveAll(anyList());
        verify(roomImageRepository, never()).flush();
    }

    @Test
    void reorderRoomImages_rejectsDuplicateIds() {
        RoomImage first = image(1L, 0);
        RoomImage second = image(2L, 1);
        when(roomImageRepository.findByRoom_IdOrderBySortOrderAscIdAsc(ROOM_ID))
                .thenReturn(List.of(first, second));

        AppException exception = assertThrows(AppException.class,
                () -> roomImageService.reorderRoomImages(OWNER_ID, ROOM_ID,
                        new ReorderRoomImagesRequest(List.of(1L, 1L))));

        assertEquals(ErrorCode.ROOM_IMAGE_ORDER_INVALID, exception.getErrorCode());
        verify(roomImageRepository, never()).saveAll(anyList());
    }

    @SuppressWarnings("unchecked")
    private ArgumentCaptor<List<RoomImage>> listCaptor() {
        return ArgumentCaptor.forClass(List.class);
    }

    private RoomImage image(Long id, int sortOrder) {
        RoomImage image = new RoomImage();
        image.setId(id);
        image.setRoom(room);
        image.setImageUrl(IMAGE_URL);
        image.setDeleteUrl(DELETE_URL);
        image.setSortOrder(sortOrder);
        image.setCreatedAt(LocalDateTime.now());
        return image;
    }

    private Room room() {
        User owner = new User();
        owner.setId(OWNER_ID);
        owner.setFullName("Nguyễn Văn Chủ");
        owner.setEmail("owner@example.com");

        Hostel hostel = new Hostel();
        hostel.setId(5L);
        hostel.setOwner(owner);
        hostel.setName("Nhà trọ An");
        hostel.setAddress("1 Lê Lợi");
        hostel.setProvince("TP. Hồ Chí Minh");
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
        room.setCreatedAt(LocalDateTime.now());
        return room;
    }
}
