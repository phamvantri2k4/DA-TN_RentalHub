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

    private SupabaseStorageClient supabaseStorageClient;
    private ImgBbClient imgBbClient;
    private LocalImageStorageClient localStorageClient;
    private RoomImageStorageServiceImpl storageService;

    @BeforeEach
    void setUp() {
        supabaseStorageClient = mock(SupabaseStorageClient.class);
        imgBbClient = mock(ImgBbClient.class);
        localStorageClient = mock(LocalImageStorageClient.class);
        storageService = new RoomImageStorageServiceImpl(supabaseStorageClient, imgBbClient, localStorageClient);
    }

    @Test
    void upload_uploadsNormalizedImage() throws IOException {
        when(supabaseStorageClient.isConfigured()).thenReturn(true);
        when(supabaseStorageClient.upload(anyString(), anyString(), any(byte[].class), anyString()))
                .thenReturn(new SupabaseStorageClient.StoredObject(
                        "https://project.supabase.co/storage/v1/object/public/img_rental_hub/rooms/9/room.jpg",
                        "supabase-storage://img_rental_hub/rooms/9/room.jpg"));

        RoomImageStorageService.StoredImage result = storageService.upload(ROOM_ID, pngFile(100, 50));

        assertEquals("https://project.supabase.co/storage/v1/object/public/img_rental_hub/rooms/9/room.jpg", result.url());
        assertEquals("supabase-storage://img_rental_hub/rooms/9/room.jpg", result.deleteUrl());
        verify(supabaseStorageClient).upload(anyString(), anyString(), any(byte[].class), anyString());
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
    void upload_fallsBackToLocalStorageWhenSupabaseIsNotConfigured() throws IOException {
        when(supabaseStorageClient.isConfigured()).thenReturn(false);
        when(localStorageClient.upload(anyString(), anyString(), any(byte[].class), anyString()))
                .thenReturn(new LocalImageStorageClient.StoredObject(
                        "http://localhost:8080/uploads/rooms/9/room.jpg",
                        "local-storage://rooms/9/room.jpg"));

        RoomImageStorageService.StoredImage result = storageService.upload(ROOM_ID, pngFile(20, 20));

        assertEquals("http://localhost:8080/uploads/rooms/9/room.jpg", result.url());
        assertEquals("local-storage://rooms/9/room.jpg", result.deleteUrl());
    }

    @Test
    void upload_fallsBackToLocalStorageWhenSupabaseFails() throws IOException {
        when(supabaseStorageClient.isConfigured()).thenReturn(true);
        when(supabaseStorageClient.upload(anyString(), anyString(), any(byte[].class), anyString()))
                .thenThrow(new SupabaseStorageClient.SupabaseStorageException("network down"));
        when(localStorageClient.upload(anyString(), anyString(), any(byte[].class), anyString()))
                .thenReturn(new LocalImageStorageClient.StoredObject(
                        "http://localhost:8080/uploads/rooms/9/room.jpg",
                        "local-storage://rooms/9/room.jpg"));

        RoomImageStorageService.StoredImage result = storageService.upload(ROOM_ID, pngFile(20, 20));

        assertEquals("http://localhost:8080/uploads/rooms/9/room.jpg", result.url());
        assertEquals("local-storage://rooms/9/room.jpg", result.deleteUrl());
    }

    @Test
    void upload_mapsLocalStorageFailureToStorageFailure() throws IOException {
        when(supabaseStorageClient.isConfigured()).thenReturn(false);
        when(localStorageClient.upload(anyString(), anyString(), any(byte[].class), anyString()))
                .thenThrow(new IOException("disk full"));

        AppException exception = assertThrows(AppException.class,
                () -> storageService.upload(ROOM_ID, pngFile(20, 20)));

        assertEquals(ErrorCode.ROOM_IMAGE_STORAGE_FAILED, exception.getErrorCode());
        assertEquals(HttpStatus.BAD_GATEWAY, exception.getHttpStatus());
    }

    @Test
    void delete_delegatesToSupabaseForNewImages() {
        storageService.delete("supabase-storage://img_rental_hub/rooms/9/room.jpg");

        verify(supabaseStorageClient).delete("supabase-storage://img_rental_hub/rooms/9/room.jpg");
    }

    @Test
    void delete_delegatesToLocalStorageForLocalImages() {
        storageService.delete("local-storage://rooms/9/room.jpg");

        verify(localStorageClient).delete("local-storage://rooms/9/room.jpg");
    }

    @Test
    void delete_doesNotDeleteLegacyImgBbImages() {
        storageService.delete("https://ibb.co/delete/old-room");

        verify(imgBbClient).delete("https://ibb.co/delete/old-room");
        org.mockito.Mockito.verifyNoInteractions(supabaseStorageClient);
    }

    private MockMultipartFile pngFile(int width, int height) throws IOException {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(image, "png", output));
        return new MockMultipartFile("file", "room.png", "image/png", output.toByteArray());
    }
}
