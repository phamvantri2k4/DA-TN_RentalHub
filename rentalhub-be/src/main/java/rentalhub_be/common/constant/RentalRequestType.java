package rentalhub_be.common.constant;

import java.util.List;

public final class RentalRequestType {

    private RentalRequestType() {
    }

    public static final String RENT = "RENT";
    /** Yêu cầu trả phòng: người thuê xin kết thúc kỳ thuê tại phòng đang ở. */
    public static final String MOVE_OUT = "MOVE_OUT";

    /** Toàn bộ loại yêu cầu hợp lệ, dùng khi lọc danh sách yêu cầu. */
    public static final List<String> ALL = List.of(RENT, MOVE_OUT);
}
