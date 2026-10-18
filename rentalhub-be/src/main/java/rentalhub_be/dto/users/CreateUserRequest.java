package rentalhub_be.dto.users;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateUserRequest(

        @NotBlank(message = "Username không được để trống")
        @Size(min = 3, max = 100, message = "Username phải từ 3 đến 100 ký tự")
        @Pattern(regexp = "^[a-zA-Z0-9._-]+$", message = "Username chỉ được chứa chữ cái, chữ số, dấu chấm, dấu gạch dưới và dấu gạch ngang")
        String username,

        @NotBlank(message = "Mật khẩu không được để trống")
        @Size(min = 8, max = 72, message = "Mật khẩu phải từ 8 đến 72 ký tự")
        String password,

        @NotBlank(message = "Họ tên không được để trống")
        @Size(max = 150, message = "Họ tên không được vượt quá 150 ký tự")
        @Pattern(regexp = "^[\\p{L}\\s.'-]+$", message = "Họ tên chỉ được chứa chữ cái, khoảng trắng và các ký tự . ' -")
        String fullName,

        @NotBlank(message = "Email không được để trống")
        @Email(message = "Email không đúng định dạng")
        @Size(max = 254, message = "Email không được vượt quá 254 ký tự")
        String email,

        @Pattern(regexp = "^$|^[0-9]{10,15}$", message = "Số điện thoại phải gồm 10 đến 15 chữ số")
        @Size(max = 30, message = "Số điện thoại không được vượt quá 30 ký tự")
        String phone,

        @Pattern(regexp = "^$|^RENTER$|^OWNER$|^ADMIN$", message = "Vai trò chỉ nhận giá trị RENTER, OWNER hoặc ADMIN")
        String role) {

    public CreateUserRequest {
        username = username == null ? null : username.trim();
        fullName = fullName == null ? null : fullName.trim().replaceAll("\\s+", " ");
        email = email == null ? null : email.trim();
        phone = phone == null ? null : phone.trim();
        role = role == null ? null : role.trim();
    }
}
