package rentalhub_be.dto.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(

        @NotBlank(message = "Vui lòng nhập tên đăng nhập")
        @Size(min = 3, max = 100, message = "Tên đăng nhập từ 3-100 ký tự")
        @Pattern(regexp = "^[a-zA-Z0-9._-]+$", message = "Tên đăng nhập chứa ký tự không hợp lệ")
        String username,

        @NotBlank(message = "Vui lòng nhập mật khẩu")
        @Size(min = 8, max = 72, message = "Mật khẩu từ 8-72 ký tự")
        String password,

        @NotBlank(message = "Vui lòng nhập họ tên")
        @Size(max = 150, message = "Họ tên tối đa 150 ký tự")
        @Pattern(regexp = "^[\\p{L}\\s.'-]+$", message = "Họ tên chứa ký tự không hợp lệ")
        String fullName,

        @NotBlank(message = "Vui lòng nhập email")
        @Email(message = "Email không đúng định dạng")
        @Size(max = 254, message = "Email tối đa 254 ký tự")
        String email,

        @Pattern(regexp = "^$|^[0-9]{10,15}$", message = "Số điện thoại 10-15 chữ số")
        @Size(max = 30, message = "Số điện thoại tối đa 30 ký tự")
        String phone,

        @Pattern(regexp = "^$|^RENTER$|^OWNER$", message = "Vai trò không hợp lệ")
        String role) {

    public RegisterRequest {
        username = username == null ? null : username.trim();
        fullName = fullName == null ? null : fullName.trim().replaceAll("\\s+", " ");
        email = email == null ? null : email.trim();
        phone = phone == null ? null : phone.trim();
        role = role == null ? null : role.trim();
    }
}
