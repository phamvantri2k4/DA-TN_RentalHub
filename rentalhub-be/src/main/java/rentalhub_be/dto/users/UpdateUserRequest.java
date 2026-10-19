package rentalhub_be.dto.users;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateUserRequest(

        @NotBlank(message = "Họ tên không được để trống")
        @Size(max = 150, message = "Họ tên không được vượt quá 150 ký tự")
        @Pattern(regexp = "^[\\p{L}\\s.'-]+$", message = "Họ tên chỉ được chứa chữ cái, khoảng trắng và các ký tự . ' -")
        String fullName,

        @Pattern(regexp = "^$|^[0-9]{10,15}$", message = "Số điện thoại phải gồm 10 đến 15 chữ số")
        @Size(max = 30, message = "Số điện thoại không được vượt quá 30 ký tự")
        String phone,

        @Size(max = 500, message = "Địa chỉ không được vượt quá 500 ký tự")
        @Pattern(regexp = "^[\\p{L}\\p{N}\\s,./()\\-]*$", message = "Địa chỉ chỉ được chứa chữ cái, chữ số, khoảng trắng và các ký tự , . / ( ) -")
        String address,

        @NotBlank(message = "Vai trò không được để trống")
        @Pattern(regexp = "^RENTER$|^OWNER$", message = "Vai trò chỉ nhận giá trị RENTER hoặc OWNER")
        String role) {

    public UpdateUserRequest {
        fullName = fullName == null ? null : fullName.trim().replaceAll("\\s+", " ");
        phone = phone == null ? null : phone.trim();
        address = address == null ? null : address.trim();
        role = role == null ? null : role.trim();
    }
}
