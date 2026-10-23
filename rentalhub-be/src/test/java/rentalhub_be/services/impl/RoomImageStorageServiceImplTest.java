package rentalhub_be.services.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.services.RoomImageStorageService;

class RoomImageStorageServiceImplTest {

    private static final Long ROOM_ID = 9L;

    private ImgBbClient imgBbClient;
    private RoomImageStorageServiceImpl storageService;

    @BeforeEach
    void setUp() {
        imgBbClient = mock(ImgBbClient.class);
        storageService = new RoomImageStorageServiceImpl(imgBbClient);
    }

    @Test
    void upload_uploadsNormalizedImage() throws IOException {
        when(imgBbClient.isConfigured()).thenReturn(true);
        when(imgBbClient.upload(any(byte[].class), anyString()))
                .thenReturn(new ImgBbClient.UploadedImage("https://i.ibb.co/room.jpg",
                        "https://ibb.co/delete/room"));

        RoomImageStorageService.StoredImage result = storageService.upload(ROOM_ID, pngFile(100, 50));

        assertEquals("https://i.ibb.co/room.jpg", result.url());
        assertEquals("https://ibb.co/delete/room", result.deleteUrl());
        verify(imgBbClient).upload(any(byte[].class), anyString());
    }

    @Test
    void upload_rejectsEmptyFile() {
        AppException exception = assertThrows(AppException.class,
                () -> storageService.upload(ROOM_ID,
                        new MockMultipartFile("file", "room.png", "image/png", new byte[0])));

        assertEquals(ErrorCode.ROOM_IMAGE_FILE_EMPTY, exception.getErrorCode());
        assertEquals(HttpStatus.BAD_REQUEST, exception.getHttpStatus());
    }

    @Test
    void upload_rejectsUnsupportedContentType() {
        AppException exception = assertThrows(AppException.class,
                () -> storageService.upload(ROOM_ID,
                        new MockMultipartFile("file", "room.txt", "text/plain", new byte[] { 1, 2, 3 })));

        assertEquals(ErrorCode.ROOM_IMAGE_FILE_UNSUPPORTED, exception.getErrorCode());
        assertEquals(HttpStatus.BAD_REQUEST, exception.getHttpStatus());
    }

    @Test
    void upload_rejectsOversizedFile() {
        MultipartFile file = mock(MultipartFile.class);
        when(file.isEmpty()).thenReturn(false);
        when(file.getSize()).thenReturn(32L * 1024 * 1024 + 1);

        AppException exception = assertThrows(AppException.class,
                () -> storageService.upload(ROOM_ID, file));

        assertEquals(ErrorCode.ROOM_IMAGE_FILE_TOO_LARGE, exception.getErrorCode());
        assertEquals(HttpStatus.PAYLOAD_TOO_LARGE, exception.getHttpStatus());
    }

    @Test
    void upload_rejectsInvalidImageBytes() {
        AppException exception = assertThrows(AppException.class,
                () -> storageService.upload(ROOM_ID,
                        new MockMultipartFile("file", "room.png", "image/png", new byte[] { 1, 2, 3 })));

        assertEquals(ErrorCode.ROOM_IMAGE_INVALID, exception.getErrorCode());
        assertEquals(HttpStatus.BAD_REQUEST, exception.getHttpStatus());
    }

    @Test
    void upload_reportsUnavailableWhenStorageIsNotConfigured() throws IOException {
        when(imgBbClient.isConfigured()).thenReturn(false);

        AppException exception = assertThrows(AppException.class,
                () -> storageService.upload(ROOM_ID, pngFile(20, 20)));

        assertEquals(ErrorCode.ROOM_IMAGE_STORAGE_UNAVAILABLE, exception.getErrorCode());
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, exception.getHttpStatus());
    }

    @Test
    void upload_mapsImgBbFailureToStorageFailure() throws IOException {
        when(imgBbClient.isConfigured()).thenReturn(true);
        when(imgBbClient.upload(any(byte[].class), anyString()))
                .thenThrow(new ImgBbClient.ImgBbException("network down"));

        AppException exception = assertThrows(AppException.class,
                () -> storageService.upload(ROOM_ID, pngFile(20, 20)));

        assertEquals(ErrorCode.ROOM_IMAGE_STORAGE_FAILED, exception.getErrorCode());
        assertEquals(HttpStatus.BAD_GATEWAY, exception.getHttpStatus());
    }

    @Test
    void delete_delegatesToImgBbClient() {
        storageService.delete("https://ibb.co/delete/room");

        verify(imgBbClient).delete("https://ibb.co/delete/room");
    }

    private MockMultipartFile pngFile(int width, int height) throws IOException {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(image, "png", output));
        return new MockMultipartFile("file", "room.png", "image/png", output.toByteArray());
    }
}
