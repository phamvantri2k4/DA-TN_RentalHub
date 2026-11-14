package rentalhub_be.ai.model;

/** Toạ độ đã xác minh của một địa điểm tra cứu; bbox (tuỳ chọn) là hộp bao [w, s, e, n]. */
public record GeoPoint(
        double latitude,
        double longitude,
        String displayName,
        String source,
        double[] bbox) {

    public GeoPoint(double latitude, double longitude, String displayName, String source) {
        this(latitude, longitude, displayName, source, null);
    }
}
