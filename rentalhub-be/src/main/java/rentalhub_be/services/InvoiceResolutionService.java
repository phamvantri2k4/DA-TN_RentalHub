package rentalhub_be.services;

import rentalhub_be.entities.Invoice;
import rentalhub_be.entities.RentalContract;

public interface InvoiceResolutionService {

    /**
     * Phát hành hóa đơn PENDING_UTILITY của phòng/kỳ nếu điện nước đã lưu hợp
     * lệ (tổng > 0 hoặc đã xác nhận không phát sinh). Không có hóa đơn chờ hoặc
     * chưa đủ điều kiện thì không làm gì. Gọi sau khi lưu điện nước / xác nhận.
     */
    void resolveForPeriod(Long roomId, int periodYear, int periodMonth);

    /**
     * Phát hành hóa đơn chờ cụ thể khi hợp đồng đã kết thúc; điện nước thiếu
     * thì phát hành với tổng 0 phí điện nước (snapshot kỳ cuối của hợp đồng).
     */
    Invoice resolvePendingForEndedContract(Invoice invoice, RentalContract contract);
}
