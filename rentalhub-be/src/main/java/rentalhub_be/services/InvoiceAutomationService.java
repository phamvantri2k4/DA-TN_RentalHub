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
     * Quét hóa đơn PENDING_UTILITY của hợp đồng đã kết thúc để phát hành kỳ
     * cuối (điện nước thiếu thì phát hành với phí 0). Trả số hóa đơn giải quyết.
     */
    int resolvePendingInvoicesForEndedContracts(java.time.LocalDateTime now);
}
