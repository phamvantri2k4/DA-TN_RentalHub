package rentalhub_be.ai.nlu;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class VietnameseTextNormalizerTest {

    @Test
    void normalize_removesDiacriticsAndCase() {
        assertEquals("phong tro dai hoc quy nhon", VietnameseTextNormalizer.normalize("Phòng trọ Đại Học Quy Nhơn"));
    }

    @Test
    void normalize_convertsDStroke() {
        assertEquals("di hoc", VietnameseTextNormalizer.normalize("đi học"));
    }

    @Test
    void normalizeForExtraction_keepsNumericSeparators() {
        assertEquals("phong 2-3 trieu 20-25m2", VietnameseTextNormalizer.normalizeForExtraction("Phòng 2-3 triệu 20-25m2"));
        assertEquals("1.5 trieu", VietnameseTextNormalizer.normalizeForExtraction("1.5 triệu"));
    }

    @Test
    void tokens_skipsEmptyAndSplits() {
        assertEquals(List.of("phong", "101"), VietnameseTextNormalizer.tokens("  Phòng   101 "));
    }

    @Test
    void containsPhrase_matchesOnWordBoundariesOnly() {
        assertTrue(VietnameseTextNormalizer.containsPhrase("phong co may lanh", "may lanh"));
        assertFalse(VietnameseTextNormalizer.containsPhrase("phong co maylanh", "may lanh"));
    }

    @Test
    void normalizeKey_removesSpaces() {
        assertEquals("quynhon", VietnameseTextNormalizer.normalizeKey("Quy Nhơn"));
    }
}
