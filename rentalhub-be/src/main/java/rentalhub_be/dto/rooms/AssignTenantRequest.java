package rentalhub_be.dto.rooms;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Thêm người ở chung vào phòng đã có người thuê chính; người ở chung
 * không cần tài khoản trên hệ thống, chỉ cần thông tin liên hệ.
 */
public record AssignTenantRequest(

        @NotBlank(message = "Vui lòng nhập họ tên người ở chung")
        @Size(max = 150, message = "Họ tên tối đa 150 ký tự")
        @Pattern(regexp = "^[\\p{L}\\s.'-]+$", message = "Họ tên chứa ký tự không hợp lệ")
        String fullName,

        @NotBlank(message = "Vui lòng nhập số điện thoại")
        @Pattern(regexp = "^[0-9]{10,15}$", message = "Số điện thoại phải gồm 10 đến 15 chữ số")
        @Size(max = 30, message = "Số điện thoại không được vượt quá 30 ký tự")
        String phone,

        @Email(message = "Email không đúng định dạng")
        @Size(max = 254, message = "Email không được vượt quá 254 ký tự")
        String email,

        @Size(max = 500, message = "Ghi chú tối đa 500 ký tự")
        String note) {

    public AssignTenantRequest {
        fullName = fullName == null ? null : fullName.trim().replaceAll("\\s+", " ");
        phone = phone == null ? null : phone.trim();
        email = email == null ? null : email.trim();
        note = note == null ? null : note.trim();
    }
}
