package rentalhub_be.common.constant;

import java.util.List;

public final class RentalRequestStatus {

    private RentalRequestStatus() {
    }

    public static final String PENDING = "PENDING";
    public static final String ACCEPTED = "ACCEPTED";
    public static final String REJECTED = "REJECTED";
    public static final String CANCELLED = "CANCELLED";
    public static final String WITHDRAWN = "WITHDRAWN";

    /** Các trạng thái còn hiệu lực, không cho gửi trùng yêu cầu cùng loại cho một phòng. */
    public static final List<String> ACTIVE_STATUSES = List.of(PENDING, ACCEPTED);

    /** Toàn bộ trạng thái hợp lệ, dùng khi lọc danh sách yêu cầu. */
    public static final List<String> ALL = List.of(PENDING, ACCEPTED, REJECTED, CANCELLED, WITHDRAWN);
}
