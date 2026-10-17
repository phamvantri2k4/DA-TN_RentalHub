package rentalhub_be.common.response;

import java.util.List;
import lombok.Getter;
import rentalhub_be.common.exception.ErrorCode;

public class ValidationErrorResponse extends ErrorResponse {

    @Getter
    private final List<FieldError> details;

    public ValidationErrorResponse(List<FieldError> details) {
        super(400, "Yêu cầu không hợp lệ", ErrorCode.VALIDATION_FAILED, "Dữ liệu đầu vào không hợp lệ");
        this.details = details;
    }

    @Getter
    public static class FieldError {
        private final String field;
        private final String message;

        public FieldError(String field, String message) {
            this.field = field;
            this.message = message;
        }
    }
}
