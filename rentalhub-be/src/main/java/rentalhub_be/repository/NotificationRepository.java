package rentalhub_be.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import rentalhub_be.entities.Notification;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    /** Thông báo của một người, mới trước. */
    Page<Notification> findByUser_IdOrderByCreatedAtDescIdDesc(Long userId, Pageable pageable);

    /** Đếm thông báo chưa đọc — dùng cho badge trên topbar (polling nhẹ). */
    long countByUser_IdAndIsReadFalse(Long userId);
}
