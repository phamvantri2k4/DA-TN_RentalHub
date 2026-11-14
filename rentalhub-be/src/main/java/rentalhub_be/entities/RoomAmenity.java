package rentalhub_be.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.util.Objects;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Liên kết phòng – tiện ích (bảng {@code RoomAmenities} có sẵn từ V1). Chỉ đọc để lọc
 * tiện ích trong AI Search. Nếu bảng chưa có dữ liệu thì lọc tiện ích sẽ trả về rỗng và
 * được xử lý bằng cơ chế "gần đúng" (near-match) có công bố rõ ràng.
 */
@Entity
@Table(name = "RoomAmenities")
@IdClass(RoomAmenity.RoomAmenityId.class)
@Getter
@Setter
@NoArgsConstructor
public class RoomAmenity {

    @Id
    @Column(name = "RoomId", nullable = false)
    private Long roomId;

    @Id
    @Column(name = "AmenityId", nullable = false)
    private Long amenityId;

    @Column(name = "Note", length = 255)
    private String note;

    @Getter
    @Setter
    @NoArgsConstructor
    public static class RoomAmenityId implements Serializable {

        private Long roomId;
        private Long amenityId;

        public RoomAmenityId(Long roomId, Long amenityId) {
            this.roomId = roomId;
            this.amenityId = amenityId;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof RoomAmenityId that)) {
                return false;
            }
            return Objects.equals(roomId, that.roomId) && Objects.equals(amenityId, that.amenityId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(roomId, amenityId);
        }
    }
}
