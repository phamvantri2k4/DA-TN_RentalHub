package rentalhub_be.dto.rentalrequests;

/**
 * Số yêu cầu đang chờ xử lý của người dùng hiện tại: tổng số và riêng số yêu
 * cầu trả trọ. Dùng cho badge điều hướng (người thuê biết mình đang chờ duyệt
 * bao nhiêu yêu cầu, chủ trọ biết còn bao nhiêu việc cần xử lý).
 */
public record RentalRequestPendingSummary(long total, long moveOut) {
}
