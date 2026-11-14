package rentalhub_be.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Tiện ích phòng (bảng {@code Amenities} có sẵn từ V1). Chỉ đọc để phục vụ lọc tiện ích
 * trong AI Search; mã tiện ích dùng cho tiêu chí là {@code Code} (ví dụ AIR_CONDITIONER).
 */
@Entity
@Table(name = "Amenities")
@Getter
@Setter
@NoArgsConstructor
public class Amenity {

    @Id
    @Column(name = "Id")
    private Long id;

    @Column(name = "Code", nullable = false, length = 50)
    private String code;

    @Column(name = "Name", nullable = false, length = 150)
    private String name;

    @Column(name = "Category", length = 80)
    private String category;

    @Column(name = "IsActive", nullable = false)
    private boolean active;
}
