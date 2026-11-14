package rentalhub_be.ai.search;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class CoverImagePickerTest {

    private static final Long ROOM_ID = 9L;

    @Test
    void acceptsImageWhoseFileNameBelongsToTheSameRoom() {
        assertTrue(CoverImagePicker.isUsable(ROOM_ID, "https://i.ibb.co/abc/room-9-1699999999.jpg"));
        assertEquals("https://i.ibb.co/abc/room-9-1699999999.jpg",
                CoverImagePicker.pickOrPlaceholder(ROOM_ID,
                        List.of("https://i.ibb.co/abc/room-9-1699999999.jpg")));
    }

    @Test
    void rejectsImageBorrowedFromAnotherRoom() {
        assertFalse(CoverImagePicker.isUsable(ROOM_ID, "https://i.ibb.co/abc/room-8-1699999999.jpg"));
        assertEquals(CoverImagePicker.PLACEHOLDER, CoverImagePicker.pickOrPlaceholder(ROOM_ID,
                List.of("https://i.ibb.co/abc/room-8-1699999999.jpg")));
    }

    @Test
    void skipsInvalidCandidatesUntilAValidOwnImageIsFound() {
        List<String> candidates = List.of(
                "https://i.ibb.co/abc/room-8-1.jpg",
                "https://cdn.example.com/avatar/user-9.png",
                "https://api.qrserver.com/v1/create-qr-code/?data=room9",
                "https://i.ibb.co/abc/room-9-2.jpg");
        assertEquals("https://i.ibb.co/abc/room-9-2.jpg",
                CoverImagePicker.pickOrPlaceholder(ROOM_ID, candidates));
    }

    @Test
    void rejectsAvatarQrDataUriAndBlankValues() {
        assertFalse(CoverImagePicker.isUsable(ROOM_ID, "https://cdn.example.com/avatars/u1.jpg"));
        assertFalse(CoverImagePicker.isUsable(ROOM_ID, "https://api.qrserver.com/v1/create-qr-code/"));
        assertFalse(CoverImagePicker.isUsable(ROOM_ID, "data:image/png;base64,AAAA"));
        assertFalse(CoverImagePicker.isUsable(ROOM_ID, "   "));
        assertFalse(CoverImagePicker.isUsable(ROOM_ID, null));
    }

    @Test
    void acceptsLegacyUrlWithoutStorageNamingConvention() {
        assertTrue(CoverImagePicker.isUsable(ROOM_ID, "https://images.example.com/phong-tro-9.jpg"));
    }

    @Test
    void rejectsNonImageFilesAndUnsafeSchemes() {
        assertFalse(CoverImagePicker.isUsable(ROOM_ID, "https://example.com/contracts/room-9-1.pdf"));
        assertFalse(CoverImagePicker.isUsable(ROOM_ID, "javascript:alert(1)"));
    }

    @Test
    void returnsUnifiedPlaceholderWhenNoCandidateExists() {
        assertEquals(CoverImagePicker.PLACEHOLDER, CoverImagePicker.pickOrPlaceholder(ROOM_ID, List.of()));
        assertEquals(CoverImagePicker.PLACEHOLDER, CoverImagePicker.pickOrPlaceholder(ROOM_ID, null));
    }
}
