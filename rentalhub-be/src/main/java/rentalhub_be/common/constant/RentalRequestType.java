package rentalhub_be.common.constant;

public final class RentalRequestType {

    private RentalRequestType() {
    }

    public static final String RENT = "RENT";
    public static final String VIEWING = "VIEWING";
    /** Yêu cầu trả phòng: người thuê xin kết thúc kỳ thuê tại phòng đang ở. */
    public static final String MOVE_OUT = "MOVE_OUT";
}
