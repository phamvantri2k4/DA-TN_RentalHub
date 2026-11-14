package rentalhub_be.ai.embedding;

/** Vector and its real model identity, including the provider actually used for this request. */
public record EmbeddingResult(double[] vector, String model, int dimensions) {

    public EmbeddingResult {
        if (vector == null || vector.length == 0) {
            throw new IllegalArgumentException("Embedding vector must not be empty");
        }
        if (model == null || model.isBlank()) {
            throw new IllegalArgumentException("Embedding model identity must not be blank");
        }
        if (dimensions != vector.length) {
            throw new IllegalArgumentException("Embedding dimensions must match vector length");
        }
    }
}
