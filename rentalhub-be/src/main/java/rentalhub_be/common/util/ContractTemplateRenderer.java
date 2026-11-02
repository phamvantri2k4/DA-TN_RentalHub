package rentalhub_be.common.util;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Stream;
import rentalhub_be.entities.Hostel;
import rentalhub_be.entities.RentalRequest;
import rentalhub_be.entities.Room;
import rentalhub_be.entities.User;

/**
 * Mẫu hợp đồng thuê phòng trọ chuẩn của hệ thống. Thông tin bên cho thuê, bên thuê,
 * phòng và giá cả được ánh xạ tự động từ dữ liệu của yêu cầu thuê.
 */
public final class ContractTemplateRenderer {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private ContractTemplateRenderer() {
    }

    public static String renderDefaultTerms(
            RentalRequest rentalRequest,
            LocalDateTime startDate,
            LocalDateTime endDate,
            BigDecimal monthlyPrice,
            BigDecimal deposit,
            Integer paymentDueDay) {
        Room room = rentalRequest.getRoom();
        Hostel hostel = room.getHostel();
        User owner = hostel.getOwner();
        User renter = rentalRequest.getRenter();

        String hostelAddress = Stream.of(hostel.getAddress(), hostel.getWard(), hostel.getProvince())
                .filter(Objects::nonNull)
                .filter(part -> !part.isBlank())
                .reduce((left, right) -> left + ", " + right)
                .orElse("");

        String endDateText = endDate != null
                ? DATE_FORMAT.format(endDate)
                : "không xác định thời hạn";
        String paymentText = paymentDueDay != null
                ? "Bên B thanh toán tiền phòng trước ngày " + paymentDueDay + " hàng tháng."
                : "Thời điểm thanh toán tiền phòng do hai bên thỏa thuận.";

        return String.join("\n",
                "Căn cứ vào nhu cầu và khả năng của hai bên, hôm nay ngày "
                        + DATE_FORMAT.format(startDate) + ", tại "
                        + (hostelAddress.isEmpty() ? hostel.getName() : hostelAddress)
                        + ", chúng tôi gồm:",
                "",
                "BÊN CHO THUÊ (BÊN A):",
                "Họ và tên: " + owner.getFullName(),
                "Số điện thoại: " + (owner.getPhone() != null ? owner.getPhone() : "..........................."),
                "Email: " + owner.getEmail(),
                "",
                "BÊN THUÊ (BÊN B):",
                "Họ và tên: " + renter.getFullName(),
                "Số điện thoại: " + (renter.getPhone() != null ? renter.getPhone() : "..........................."),
                "Email: " + renter.getEmail(),
                "",
                "Hai bên thống nhất và chấp nhận thực hiện các điều khoản sau:",
                "",
                "Điều 1. Đối tượng hợp đồng",
                "Bên A đồng ý cho Bên B thuê phòng \"" + room.getName() + "\" tại nhà trọ "
                        + hostel.getName() + (hostelAddress.isEmpty() ? "." : ", địa chỉ " + hostelAddress + "."),
                "",
                "Điều 2. Giá thuê và tiền cọc",
                "1. Giá thuê: " + formatMoney(monthlyPrice) + " đồng/tháng.",
                "2. Tiền cọc: Bên B đã đặt cọc " + formatMoney(deposit)
                        + " đồng; tiền cọc được hoàn trả khi Bên B trả phòng đúng cam kết và không gây hư hỏng.",
                "",
                "Điều 3. Thời hạn thuê",
                "Hợp đồng có hiệu lực từ ngày " + DATE_FORMAT.format(startDate)
                        + " đến " + endDateText + ".",
                "",
                "Điều 4. Thanh toán",
                "1. " + paymentText,
                "2. Tiền điện, nước, wifi và các dịch vụ khác được thanh toán theo thỏa thuận hàng tháng.",
                "",
                "Điều 5. Quy định chung",
                "1. Bên B giữ gìn tài sản và trang thiết bị của phòng; hư hỏng do Bên B gây ra sẽ được trừ vào tiền cọc.",
                "2. Bên B không tự ý sửa chữa, thay đổi kết cấu phòng khi chưa được Bên A đồng ý.",
                "3. Bên B không được nhượng lại hợp đồng hoặc cho người khác ở chung/giữ lại khi chưa có sự đồng ý của Bên A.",
                "4. Khi kết thúc hợp đồng, Bên B trả phòng trong tình trạng ban đầu và thanh toán đầy đủ các khoản phí còn lại.",
                "5. Hai bên cam kết thực hiện đúng các điều khoản; mọi thay đổi phải được hai bên đồng ý bằng văn bản.");
    }

    private static String formatMoney(BigDecimal amount) {
        return String.format(Locale.forLanguageTag("vi-VN"), "%,d", amount.longValueExact());
    }
}
