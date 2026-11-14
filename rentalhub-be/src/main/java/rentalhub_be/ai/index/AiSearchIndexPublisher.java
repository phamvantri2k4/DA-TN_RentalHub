package rentalhub_be.ai.index;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/**
 * Phát sự kiện đồng bộ chỉ mục AI Search từ các luồng nghiệp vụ (tạo/sửa/ẩn/xoá tin đăng,
 * phòng, nhà trọ). Việc phát sự kiện không chặn phản hồi API: xử lý thật diễn ra sau commit,
 * bất đồng bộ, và có bộ lập lịch thử lại khi lỗi.
 */
@Component
public class AiSearchIndexPublisher {

    private final ApplicationEventPublisher eventPublisher;

    public AiSearchIndexPublisher(ApplicationEventPublisher eventPublisher) {
        this.eventPublisher = eventPublisher;
    }

    /** Tin đăng tạo mới/cập nhật/đổi trạng thái. */
    public void postChanged(Long postId) {
        publish(AiSearchEventType.UPSERT_POST, postId);
    }

    /** Tin đăng bị xoá. */
    public void postDeleted(Long postId) {
        publish(AiSearchEventType.DELETE_POST, postId);
    }

    /** Phòng thay đổi nội dung (giá, diện tích) hoặc trạng thái. */
    public void roomChanged(Long roomId) {
        publish(AiSearchEventType.REINDEX_ROOM, roomId);
    }

    /** Phòng bị xoá. */
    public void roomDeleted(Long roomId) {
        publish(AiSearchEventType.DELETE_ROOM, roomId);
    }

    /** Nhà trọ thay đổi địa chỉ/toạ độ/tên. */
    public void hostelChanged(Long hostelId) {
        publish(AiSearchEventType.REINDEX_HOSTEL, hostelId);
    }

    /** Nhà trọ bị xoá. */
    public void hostelDeleted(Long hostelId) {
        publish(AiSearchEventType.DELETE_HOSTEL, hostelId);
    }

    private void publish(AiSearchEventType type, Long id) {
        if (id == null) {
            return;
        }
        eventPublisher.publishEvent(new AiSearchIndexEvent(type, id));
    }
}
