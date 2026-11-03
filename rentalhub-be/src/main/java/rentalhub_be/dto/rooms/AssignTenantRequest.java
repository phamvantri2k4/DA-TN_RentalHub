package rentalhub_be.dto.rooms;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Thêm người ở mới vào phòng đang có hợp đồng hiệu lực (move-in).
 * Người ở chung không cần tài khoản trên hệ thống, chỉ cần thông tin liên hệ;
 * phí phụ thu (nếu có thỏa thuận) sẽ được cộng vào giá thuê hợp đồng.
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
        String note,

        /** Ngày bắt đầu ở; bỏ trống thì tính từ hiện tại. */
        LocalDateTime startDate,

        /** Phí phụ thu thỏa thuận/tháng; không bắt buộc, có thể bằng 0. */
        @DecimalMin(value = "0", message = "Phí phụ thu phải lớn hơn hoặc bằng 0")
        @Digits(integer = 16, fraction = 2, message = "Phí phụ thu tối đa 2 chữ số thập phân")
        BigDecimal additionalRent) {

    public AssignTenantRequest {
        fullName = fullName == null ? null : fullName.trim().replaceAll("\\s+", " ");
        phone = phone == null ? null : phone.trim();
        email = email == null ? null : email.trim();
        note = note == null ? null : note.trim();
    }
}
