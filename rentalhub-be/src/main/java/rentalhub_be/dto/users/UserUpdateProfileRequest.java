package rentalhub_be.dto.users;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UserUpdateProfileRequest(

        @Size(max = 150, message = "Họ tên không được vượt quá 150 ký tự")
        @Pattern(regexp = "^[\\p{L}\\s.'-]*$", message = "Họ tên chỉ được chứa chữ cái, khoảng trắng và các ký tự . ' -")
        String fullName,

        @Email(message = "Email không đúng định dạng")
        @Size(max = 254, message = "Email không được vượt quá 254 ký tự")
        String email,

        @Pattern(regexp = "^$|^[0-9]{10,15}$", message = "Số điện thoại phải gồm 10 đến 15 chữ số")
        @Size(max = 30, message = "Số điện thoại không được vượt quá 30 ký tự")
        String phone,

        @Size(max = 500, message = "Địa chỉ không được vượt quá 500 ký tự")
        @Pattern(regexp = "^[\\p{L}\\p{N}\\s,./()\\-]*$", message = "Địa chỉ chỉ được chứa chữ cái, chữ số, khoảng trắng và các ký tự , . / ( ) -")
        String address) {

    public UserUpdateProfileRequest {
        fullName = fullName == null ? null : fullName.trim().replaceAll("\\s+", " ");
        email = email == null ? null : email.trim();
        phone = phone == null ? null : phone.trim();
        address = address == null ? null : address.trim();
    }
}
