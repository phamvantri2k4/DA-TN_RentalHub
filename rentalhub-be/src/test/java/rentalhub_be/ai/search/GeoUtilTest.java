package rentalhub_be.ai.search;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class GeoUtilTest {

    @Test
    void haversine_samePoint_isZero() {
        assertEquals(0.0, GeoUtil.haversineKm(13.76, 109.21, 13.76, 109.21), 1e-9);
    }

    @Test
    void haversine_hanoiToHoChiMinh_isAbout1140Km() {
        double distance = GeoUtil.haversineKm(21.0285, 105.8542, 10.8231, 106.6297);
        assertTrue(distance > 1100 && distance < 1180, "Khoảng cách Hà Nội–TP.HCM bất thường: " + distance);
    }

    @Test
    void boundingBox_containsCenterAndExpandsWithRadius() {
        double lat = 13.7663;
        double lng = 109.2196;
        double[] box = GeoUtil.boundingBox(lat, lng, 5.0);
        double minLat = box[0];
        double maxLat = box[1];
        double minLng = box[2];
        double maxLng = box[3];

        assertTrue(minLat < lat && lat < maxLat, "Vĩ độ tâm phải nằm trong hộp bao");
        assertTrue(minLng < lng && lng < maxLng, "Kinh độ tâm phải nằm trong hộp bao");

        double[] wider = GeoUtil.boundingBox(lat, lng, 10.0);
        assertTrue(wider[0] < minLat && wider[2] < minLng, "Bán kính lớn hơn phải cho hộp bao rộng hơn");
    }
}
