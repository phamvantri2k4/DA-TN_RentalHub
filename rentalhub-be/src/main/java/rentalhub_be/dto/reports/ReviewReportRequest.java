package rentalhub_be.dto.reports;

import jakarta.validation.constraints.Size;

/** Yêu cầu admin xử lý một báo cáo: đổi trạng thái kèm ghi chú. */
public record ReviewReportRequest(

        @Size(max = 2000, message = "Ghi chú tối đa 2000 ký tự")
        String reviewNote) {
}
