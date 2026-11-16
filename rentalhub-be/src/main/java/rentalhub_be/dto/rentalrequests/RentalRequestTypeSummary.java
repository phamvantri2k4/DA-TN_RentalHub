package rentalhub_be.dto.rentalrequests;

/**
 * Số yêu cầu theo từng loại trong phạm vi đang xem (toàn bộ, một nhà trọ hay
 * một phòng, có thể kèm bộ lọc trạng thái). Dùng cho các tab phân loại ở trang
 * yêu cầu để chủ trọ/người thuê nắm nhanh khối lượng từng nhóm.
 */
public record RentalRequestTypeSummary(long total, long rent, long viewing, long moveOut) {
}
