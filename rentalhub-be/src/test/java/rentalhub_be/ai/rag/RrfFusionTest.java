package rentalhub_be.ai.rag;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RrfFusionTest {

    @Test
    void fuse_rewardsDocumentsRankedHighInBothChannels() {
        List<Long> structured = List.of(2L, 1L, 3L);
        List<Long> vector = List.of(2L, 3L, 1L);

        Map<Long, Double> fused = RrfFusion.fuse(structured, vector, 60);

        // Tài liệu 2 đứng hạng 1 ở cả hai kênh → điểm cao nhất.
        assertTrue(fused.get(2L) > fused.get(1L), "doc2 phải cao hơn doc1");
        assertTrue(fused.get(2L) > fused.get(3L), "doc2 phải cao hơn doc3");
        // Tính đối xứng: doc1 và doc3 xuất hiện ở hạng đối xứng nên bằng điểm.
        assertEquals(fused.get(1L), fused.get(3L), 1e-9);
    }

    @Test
    void fuse_handlesSingleChannelAndNulls() {
        Map<Long, Double> onlyStructured = RrfFusion.fuse(List.of(10L, 20L), List.of(), 60);
        assertEquals(1.0 / 61.0, onlyStructured.get(10L), 1e-9);
        assertEquals(1.0 / 62.0, onlyStructured.get(20L), 1e-9);

        Map<Long, Double> nullStructured = RrfFusion.fuse(null, List.of(7L), 60);
        assertEquals(1.0 / 61.0, nullStructured.get(7L), 1e-9);
    }

    @Test
    void normalize_mapsTopScoreToOne() {
        Map<Long, Double> normalized = RrfFusion.normalize(Map.of(1L, 0.5, 2L, 0.25));
        assertEquals(1.0, normalized.get(1L), 1e-9);
        assertEquals(0.5, normalized.get(2L), 1e-9);
        assertTrue(RrfFusion.normalize(Map.of()).isEmpty());
    }
}
