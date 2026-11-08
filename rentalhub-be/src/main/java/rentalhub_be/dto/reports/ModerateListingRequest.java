package rentalhub_be.dto.reports;

import jakarta.validation.constraints.Pattern;

/**
 * Yêu cầu kiểm duyệt tin đăng của admin khi xử lý báo cáo: ẩn (HIDDEN) hoặc
 * hiển thị lại (PUBLISHED) — đồng bộ với trạng thái tin đăng của chủ trọ.
 */
public record ModerateListingRequest(

        @Pattern(regexp = "PUBLISHED|HIDDEN", message = "Trạng thái chỉ nhận giá trị PUBLISHED hoặc HIDDEN")
        String status) {
}
