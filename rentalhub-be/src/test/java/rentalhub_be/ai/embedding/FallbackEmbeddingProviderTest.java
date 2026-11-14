package rentalhub_be.ai.embedding;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;

/** Provider dự phòng phải khai báo model thực sự tạo vector để tránh trộn không gian embedding. */
class FallbackEmbeddingProviderTest {

    private EmbeddingProvider primary() {
        return mock(EmbeddingProvider.class);
    }

    @Test
    void usesPrimaryWhenItSucceeds() {
        EmbeddingProvider primary = primary();
        when(primary.model()).thenReturn("openai-x");
        when(primary.dimensions()).thenReturn(3);
        double[] expected = {1.0, 0.0, 0.0};
        when(primary.embed("hi")).thenReturn(expected);

        FallbackEmbeddingProvider provider = new FallbackEmbeddingProvider(
                primary, new LocalHashEmbeddingProvider("local", 3));

        assertArrayEquals(expected, provider.embed("hi"));
        assertEquals("openai-x", provider.model());
        assertEquals(3, provider.dimensions());
    }

    @Test
    void fallsBackToLocalWhenPrimaryThrows() {
        EmbeddingProvider primary = primary();
        when(primary.dimensions()).thenReturn(8);
        when(primary.embed("hi")).thenThrow(new IllegalStateException("embedding API sập"));

        EmbeddingProvider local = new LocalHashEmbeddingProvider("local", 8);
        FallbackEmbeddingProvider provider = new FallbackEmbeddingProvider(primary, local);

        double[] vector = provider.embed("hi");

        assertEquals(8, vector.length);
        assertArrayEquals(local.embed("hi"), vector);
        assertEquals("local", provider.embedResult("hi").model());
    }

    @Test
    void fallsBackToLocalWhenPrimaryReturnsWrongSize() {
        EmbeddingProvider primary = primary();
        when(primary.dimensions()).thenReturn(8);
        when(primary.embed("hi")).thenReturn(new double[] {1.0, 2.0});

        EmbeddingProvider local = new LocalHashEmbeddingProvider("local", 8);
        FallbackEmbeddingProvider provider = new FallbackEmbeddingProvider(primary, local);

        assertEquals(8, provider.embed("hi").length);
    }
}
