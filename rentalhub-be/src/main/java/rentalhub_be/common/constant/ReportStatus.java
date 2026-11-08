package rentalhub_be.common.constant;

import java.util.List;

/** Trạng thái xử lý báo cáo vi phạm tin đăng — bảng `PostReports` (CK_PostReports_Status). */
public final class ReportStatus {

    private ReportStatus() {
    }

    public static final String PENDING = "PENDING";
    public static final String REVIEWING = "REVIEWING";
    public static final String ACCEPTED = "ACCEPTED";
    public static final String REJECTED = "REJECTED";
    public static final String CLOSED = "CLOSED";

    /** Tất cả trạng thái hợp lệ — dùng cho validate input lọc. */
    public static final List<String> ALL = List.of(PENDING, REVIEWING, ACCEPTED, REJECTED, CLOSED);
}
