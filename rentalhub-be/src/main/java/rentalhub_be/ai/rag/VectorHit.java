package rentalhub_be.ai.rag;

/** Một kết quả truy xuất vector: mã bài đăng và điểm tương đồng cosine với truy vấn. */
public record VectorHit(Long postId, double cosine) {
}
