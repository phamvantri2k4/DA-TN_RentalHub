package rentalhub_be.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

/**
 * Bộ nhớ địa điểm tham chiếu + kết quả geocoding để AI Search tính khoảng cách thật
 * bằng Haversine. QueryKey là chuỗi đã chuẩn hoá không dấu (duy nhất).
 *
 * <p>Chứa các điểm tham chiếu đã xác minh (nguồn OSM) được seed có chủ đích trong migration V28 —
 * KHÔNG phải dữ liệu tin đăng giả. Khi kích hoạt external geocoder, kết quả tìm được cũng được
 * cache vào bảng này để tránh gọi dịch vụ ngoài lặp lại.</p>
 */
@Entity
@Table(name = "GeocodingCache")
@Getter
@Setter
@NoArgsConstructor
public class GeocodingCache {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "Id")
    private Long id;

    @Column(name = "QueryKey", nullable = false, length = 255)
    private String queryKey;

    @Column(name = "QueryText", nullable = false, length = 255)
    private String queryText;

    @Column(name = "Latitude", nullable = false, precision = 10, scale = 7)
    private BigDecimal latitude;

    @Column(name = "Longitude", nullable = false, precision = 10, scale = 7)
    private BigDecimal longitude;

    @Column(name = "DisplayName", nullable = false, length = 500)
    private String displayName;

    /** Nguồn toạ độ: SEED (migration), OSM (external geocoder), MANUAL. */
    @Column(name = "Source", nullable = false, length = 30)
    private String source;

    /**
     * Hộp bao địa lý [west, south, east, north] của địa danh (từ OSM extent) — dùng để xếp hạng
     * phòng NẰM TRONG địa danh khi không nêu bán kính. NULL = không có hộp bao.
     */
    @Column(name = "ExtentBbox", length = 500)
    private String extentBbox;

    @Generated(event = EventType.INSERT)
    @Column(name = "FetchedAt", nullable = false, insertable = false, updatable = false)
    private LocalDateTime fetchedAt;
}
