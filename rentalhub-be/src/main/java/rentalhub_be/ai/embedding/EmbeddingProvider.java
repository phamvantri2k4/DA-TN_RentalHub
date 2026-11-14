package rentalhub_be.ai.embedding;

/** Nhà cung cấp vector embedding cho tìm kiếm ngữ nghĩa (semantic). */
public interface EmbeddingProvider {

    /** Tên model, lưu vào tài liệu để biết vector thuộc model nào. */
    String model();

    int dimensions();

    /** Sinh vector embedding cho văn bản; luôn trả vector độ dài {@link #dimensions()}. */
    double[] embed(String text);

    /** Sinh vector cùng với danh tính model thực sự đã tạo ra nó. */
    default EmbeddingResult embedResult(String text) {
        double[] vector = embed(text);
        return new EmbeddingResult(vector, model(), vector.length);
    }
}
