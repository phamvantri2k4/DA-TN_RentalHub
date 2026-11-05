package rentalhub_be.services;

import rentalhub_be.entities.RentalContract;

public interface InvoiceAutomationService {

    /**
     * Đảm bảo hợp đồng có hóa đơn của kỳ: đã có thì bỏ qua; chưa có và đã đến
     * hạn thì tạo (PENDING_UTILITY hoặc phát hành luôn nếu có điện nước).
     */
    void ensureInvoiceForPeriod(
            RentalContract contract, int periodYear, int periodMonth, java.time.LocalDate today);

    /**
     * Nhắc chủ trọ ghi điện nước trước hạn 3 ngày khi thiếu điện nước hoặc tổng
     * 0 chưa xác nhận; đã đủ dữ liệu thì log chờ chuyển SKIPPED.
     */
    void remindOwnerIfNeeded(
            RentalContract contract, int periodYear, int periodMonth, java.time.LocalDate today);

    /** Chuyển hóa đơn UNPAID quá hạn sang OVERDUE. Trả số hóa đơn chuyển. */
    int transitionOverdueInvoices(java.time.LocalDate today);

    /**
     * Nhắc người thuê thanh toán các hóa đơn đã quá hạn (OVERDUE). Mỗi hóa đơn
     * chỉ gửi một lần; log FAILED còn lượt thì gửi lại. Trả số lượt đã xử lý.
     */
    int remindRentersOfOverdueInvoices(java.time.LocalDate today);

    /**
     * Gửi email cảnh báo chủ trọ về các hóa đơn quá hạn (OVERDUE) của người
     * thuê theo từng cấp độ mốc quá hạn (mặc định 0/3/7/15 ngày). Mỗi hóa đơn
     * chỉ gửi một lần cho mỗi cấp độ; log FAILED còn lượt thì gửi lại. Không gửi
     * khi hóa đơn đã PAID/CANCELLED. Trả số email đã xử lý (gửi hoặc thử gửi).
     */
    int notifyOwnersOfOverdueInvoices(java.time.LocalDate today);

    /**
     * Quét hóa đơn PENDING_UTILITY của hợp đồng đã kết thúc để phát hành kỳ
     * cuối (điện nước thiếu thì phát hành với phí 0). Trả số hóa đơn giải quyết.
     */
    int resolvePendingInvoicesForEndedContracts(java.time.LocalDateTime now);
}
