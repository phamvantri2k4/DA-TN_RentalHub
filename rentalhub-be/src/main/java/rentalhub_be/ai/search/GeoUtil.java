package rentalhub_be.ai.search;

/** Tiện ích địa lý: khoảng cách Haversine và hộp bao (bounding box) cho lọc theo bán kính. */
public final class GeoUtil {

    private static final double EARTH_RADIUS_KM = 6371.0088;
    private static final double KM_PER_DEGREE_LAT = 110.574;

    private GeoUtil() {
    }

    /** Khoảng cách đường chim bay giữa hai toạ độ (km). */
    public static double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return EARTH_RADIUS_KM * c;
    }

    /** Hộp bao [minLat, maxLat, minLng, maxLng] quanh tâm trong bán kính km. */
    public static double[] boundingBox(double latitude, double longitude, double radiusKm) {
        double latDelta = radiusKm / KM_PER_DEGREE_LAT;
        double cosLat = Math.max(Math.cos(Math.toRadians(latitude)), 1e-6);
        double lngDelta = radiusKm / (KM_PER_DEGREE_LAT * cosLat);
        return new double[] {
                latitude - latDelta,
                latitude + latDelta,
                longitude - lngDelta,
                longitude + lngDelta
        };
    }
}
