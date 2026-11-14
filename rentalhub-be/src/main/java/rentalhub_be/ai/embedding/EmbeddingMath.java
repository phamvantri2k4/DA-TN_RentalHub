package rentalhub_be.ai.embedding;

import java.util.List;

/** Tiện ích vector: cosine, chuẩn hoá L2, mã hoá/giải mã JSON. */
public final class EmbeddingMath {

    private EmbeddingMath() {
    }

    public static double cosine(double[] a, double[] b) {
        if (a == null || b == null || a.length == 0 || a.length != b.length) {
            return 0.0;
        }
        double dot = 0.0;
        double normA = 0.0;
        double normB = 0.0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
            normA += a[i] * a[i];
            normB += b[i] * b[i];
        }
        if (normA == 0.0 || normB == 0.0) {
            return 0.0;
        }
        return dot / (Math.sqrt(normA) * Math.sqrt(normB));
    }

    public static void l2Normalize(double[] vector) {
        double norm = 0.0;
        for (double value : vector) {
            norm += value * value;
        }
        if (norm == 0.0) {
            return;
        }
        double inverse = 1.0 / Math.sqrt(norm);
        for (int i = 0; i < vector.length; i++) {
            vector[i] *= inverse;
        }
    }

    /** Mã hoá vector thành chuỗi JSON (mảng số) để lưu MEDIUMTEXT. */
    public static String encode(double[] vector) {
        StringBuilder builder = new StringBuilder(vector.length * 8 + 2);
        builder.append('[');
        for (int i = 0; i < vector.length; i++) {
            if (i > 0) {
                builder.append(',');
            }
            builder.append(round(vector[i]));
        }
        builder.append(']');
        return builder.toString();
    }

    public static double[] decode(String json) {
        if (json == null || json.isBlank()) {
            return new double[0];
        }
        String trimmed = json.trim();
        if (trimmed.startsWith("[")) {
            trimmed = trimmed.substring(1);
        }
        if (trimmed.endsWith("]")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        if (trimmed.isBlank()) {
            return new double[0];
        }
        String[] parts = trimmed.split(",");
        double[] vector = new double[parts.length];
        for (int i = 0; i < parts.length; i++) {
            vector[i] = Double.parseDouble(parts[i].trim());
        }
        return vector;
    }

    public static double[] toArray(List<Double> values) {
        double[] vector = new double[values.size()];
        for (int i = 0; i < values.size(); i++) {
            vector[i] = values.get(i);
        }
        return vector;
    }

    private static String round(double value) {
        // 6 chữ số thập phân đủ chính xác cho cosine, giữ dung lượng lưu trữ nhỏ.
        return String.format(java.util.Locale.ROOT, "%.6f", value);
    }
}
