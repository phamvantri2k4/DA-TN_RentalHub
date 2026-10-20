package rentalhub_be.dto.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(

        @NotBlank(message = "Vui lòng nhập tên đăng nhập hoặc email")
        @Size(max = 254, message = "Tối đa 254 ký tự")
        String identifier,

        @NotBlank(message = "Vui lòng nhập mật khẩu")
        @Size(min = 8, max = 72, message = "Mật khẩu từ 8-72 ký tự")
        String password) {
}
