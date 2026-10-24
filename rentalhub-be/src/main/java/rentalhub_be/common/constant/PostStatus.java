package rentalhub_be.common.constant;

import java.util.List;

public final class PostStatus {

    private PostStatus() {
    }

    public static final String DRAFT = "DRAFT";
    public static final String PENDING_REVIEW = "PENDING_REVIEW";
    public static final String PUBLISHED = "PUBLISHED";
    public static final String RENTED = "RENTED";
    public static final String HIDDEN = "HIDDEN";
    public static final String REJECTED = "REJECTED";
    public static final String ARCHIVED = "ARCHIVED";

    /** Các trạng thái chiếm suất tin đăng đang hoạt động của một phòng. */
    public static final List<String> ACTIVE_STATUSES = List.of(PENDING_REVIEW, PUBLISHED, RENTED);
}
