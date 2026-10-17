package rentalhub_be.common.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Getter;

@Getter
@JsonInclude(JsonInclude.Include.NON_NULL)
public class SuccessResponse<T> {

    private final int status;
    private final String code;
    private final String message;
    private final T data;

    public SuccessResponse(int status, String code, String message, T data) {
        this.status = status;
        this.code = code;
        this.message = message;
        this.data = data;
    }

    public static <T> SuccessResponse<T> ok(T data) {
        return new SuccessResponse<>(200, "Thành công", "Thực hiện thành công", data);
    }

    public static <T> SuccessResponse<T> ok(String message, T data) {
        return new SuccessResponse<>(200, "Thành công", message, data);
    }

    public static <T> SuccessResponse<T> created(T data) {
        return new SuccessResponse<>(201, "Đã tạo", "Tạo thành công", data);
    }

    public static <T> SuccessResponse<T> created(String message, T data) {
        return new SuccessResponse<>(201, "Đã tạo", message, data);
    }
}
