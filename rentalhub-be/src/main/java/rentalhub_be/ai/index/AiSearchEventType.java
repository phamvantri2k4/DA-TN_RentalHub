package rentalhub_be.ai.index;

/** Loại thay đổi cần đồng bộ chỉ mục AI Search. */
public enum AiSearchEventType {
    /** Tin đăng được tạo/cập nhật/đổi trạng thái → index lại theo bài đăng. */
    UPSERT_POST,
    /** Tin đăng bị xoá → xoá tài liệu. */
    DELETE_POST,
    /** Phòng thay đổi (giá/diện tích/trạng thái) → index lại mọi bài đăng của phòng. */
    REINDEX_ROOM,
    /** Phòng bị ẩn/không còn cho thuê → đánh dấu INACTIVE mọi tài liệu của phòng. */
    INACTIVE_ROOM,
    /** Phòng bị xoá → xoá tài liệu. */
    DELETE_ROOM,
    /** Nhà trọ thay đổi (địa chỉ/toạ độ/tên) → index lại mọi bài đăng của nhà trọ. */
    REINDEX_HOSTEL,
    /** Nhà trọ bị ẩn → đánh dấu INACTIVE. */
    INACTIVE_HOSTEL,
    /** Nhà trọ bị xoá → xoá tài liệu. */
    DELETE_HOSTEL
}
