package rentalhub_be.ai.embedding;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import rentalhub_be.ai.nlu.VietnameseConceptDictionary;
import rentalhub_be.ai.nlu.VietnameseTextNormalizer;

/**
 * Provider embedding cục bộ, tất định (deterministic) — không cần hạ tầng AI ngoài.
 *
 * <p>Sinh vector bằng "hashed bag-of-words": chuẩn hoá tiếng Việt, mở rộng khái niệm (đồng nghĩa
 * tiện ích), rồi băm unigram + bigram vào không gian {@code dimensions} chiều với dấu xác định.
 * Cosine giữa hai vector phản ánh mức trùng ngữ nghĩa/khái niệm. Cùng đầu vào luôn cho cùng
 * đầu ra nên có thể so khớp giữa tài liệu đã index và truy vấn mà không cần lưu model ngoài.</p>
 */
public class LocalHashEmbeddingProvider implements EmbeddingProvider {

    private final String model;
    private final int dimensions;

    public LocalHashEmbeddingProvider(String model, int dimensions) {
        this.model = model;
        this.dimensions = Math.max(8, dimensions);
    }

    @Override
    public String model() {
        return model;
    }

    @Override
    public int dimensions() {
        return dimensions;
    }

    @Override
    public double[] embed(String text) {
        double[] vector = new double[dimensions];
        List<String> tokens = expand(text);
        for (int i = 0; i < tokens.size(); i++) {
            addFeature(vector, tokens.get(i), 1.0);
            if (i > 0) {
                addFeature(vector, tokens.get(i - 1) + "_" + tokens.get(i), 0.6);
            }
        }
        EmbeddingMath.l2Normalize(vector);
        return vector;
    }

    /** Token hoá + mở rộng khái niệm tiện ích để câu "phòng có máy lạnh" gần "AIR_CONDITIONER". */
    private List<String> expand(String text) {
        String normalized = VietnameseTextNormalizer.normalize(text);
        List<String> tokens = new ArrayList<>(VietnameseTextNormalizer.tokens(normalized));
        for (Map.Entry<String, List<String>> entry : VietnameseConceptDictionary.AMENITY_SYNONYMS.entrySet()) {
            for (String synonym : entry.getValue()) {
                if (VietnameseTextNormalizer.containsPhrase(normalized, synonym)) {
                    tokens.addAll(VietnameseTextNormalizer.tokens(
                            entry.getKey().toLowerCase(Locale.ROOT).replace('_', ' ')));
                    break;
                }
            }
        }
        return tokens;
    }

    private void addFeature(double[] vector, String feature, double weight) {
        long hash = fnv1a(feature);
        int index = (int) Math.floorMod(hash, dimensions);
        double sign = ((hash >>> 33) & 1L) == 0L ? 1.0 : -1.0;
        vector[index] += sign * weight;
    }

    private long fnv1a(String value) {
        long hash = 0xcbf29ce484222325L;
        for (int i = 0; i < value.length(); i++) {
            hash ^= value.charAt(i);
            hash *= 0x100000001b3L;
        }
        return hash;
    }
}
