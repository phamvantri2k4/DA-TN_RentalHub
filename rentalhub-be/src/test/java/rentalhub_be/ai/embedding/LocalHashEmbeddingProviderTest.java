package rentalhub_be.ai.embedding;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LocalHashEmbeddingProviderTest {

    private final LocalHashEmbeddingProvider provider = new LocalHashEmbeddingProvider("test-model", 256);

    @Test
    void embed_isDeterministic() {
        double[] first = provider.embed("phòng trọ có máy lạnh");
        double[] second = provider.embed("phòng trọ có máy lạnh");
        assertArrayEquals(first, second);
    }

    @Test
    void embed_isInvariantToDiacritics() {
        double[] accented = provider.embed("phòng có máy lạnh");
        double[] plain = provider.embed("phong co may lanh");
        assertEquals(1.0, EmbeddingMath.cosine(accented, plain), 1e-9);
    }

    @Test
    void embed_expandsAmenitySynonymsForSemanticSimilarity() {
        double[] query = provider.embed("phòng có máy lạnh");
        double[] synonym = provider.embed("phòng có điều hoà");
        double[] unrelated = provider.embed("bàn ghế gỗ phòng khách");
        double synonymScore = EmbeddingMath.cosine(query, synonym);
        double unrelatedScore = EmbeddingMath.cosine(query, unrelated);
        assertTrue(synonymScore > unrelatedScore,
                "Câu đồng nghĩa tiện ích phải gần hơn câu không liên quan: "
                        + synonymScore + " vs " + unrelatedScore);
    }

    @Test
    void dimensions_matchesConfiguredValue() {
        assertEquals(256, provider.dimensions());
        assertEquals(256, provider.embed("x").length);
    }

    @Test
    void encodeDecode_roundTripsWithinTolerance() {
        double[] original = provider.embed("phòng trọ giá rẻ");
        double[] decoded = EmbeddingMath.decode(EmbeddingMath.encode(original));
        assertEquals(original.length, decoded.length);
        for (int i = 0; i < original.length; i++) {
            assertEquals(original[i], decoded[i], 1e-6);
        }
    }
}
