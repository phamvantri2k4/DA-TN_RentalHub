package rentalhub_be.dto.reports;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Yêu cầu tạo báo cáo vi phạm tin đăng. Người gửi tự suy ra từ token; client
 * gửi reason (+ description khi cần chi tiết).
 */
public record CreateReportRequest(

        @NotBlank(message = "Vui lòng chọn lý do báo cáo")
        @Size(max = 100, message = "Lý do báo cáo tối đa 100 ký tự")
        String reason,

        @Size(max = 2000, message = "Mô tả tối đa 2000 ký tự")
        String description) {
}
