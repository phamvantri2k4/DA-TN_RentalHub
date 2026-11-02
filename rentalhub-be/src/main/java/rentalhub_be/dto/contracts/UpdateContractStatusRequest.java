package rentalhub_be.dto.contracts;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.util.Locale;

/**
 * Yêu cầu đổi trạng thái hợp đồng do owner thao tác:
 * CANCELLED (huỷ nháp/chờ ký), ACTIVE (kích hoạt sau khi đủ chữ ký),
 * COMPLETED (kết thúc đúng hạn) hoặc TERMINATED (chấm dứt sớm).
 */
public record UpdateContractStatusRequest(

        @NotBlank(message = "Trạng thái không được để trống")
        @Pattern(regexp = "^(PENDING_SIGNATURE|ACTIVE|COMPLETED|CANCELLED|TERMINATED)$",
                message = "Trạng thái chỉ nhận giá trị PENDING_SIGNATURE, ACTIVE, COMPLETED, CANCELLED hoặc TERMINATED")
        String status) {

    public UpdateContractStatusRequest {
        status = status == null ? null : status.trim().toUpperCase(Locale.ROOT);
    }
}
