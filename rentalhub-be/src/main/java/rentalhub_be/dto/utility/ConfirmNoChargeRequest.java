package rentalhub_be.dto.utility;

import jakarta.validation.constraints.Size;

/**
 * Yêu cầu xác nhận một kỳ của phòng không phát sinh điện nước. Lưu bản ghi
 * `RoomUtilityBills` tổng 0 với cờ xác nhận, đủ điều kiện phát hành hóa đơn.
 */
public record ConfirmNoChargeRequest(

        @jakarta.validation.constraints.NotNull(message = "Vui lòng chọn tháng của kỳ thanh toán")
        @jakarta.validation.constraints.Min(value = 1, message = "Tháng phải từ 1 đến 12")
        @jakarta.validation.constraints.Max(value = 12, message = "Tháng phải từ 1 đến 12")
        Integer periodMonth,

        @jakarta.validation.constraints.NotNull(message = "Vui lòng chọn năm của kỳ thanh toán")
        @jakarta.validation.constraints.Min(value = 2000, message = "Năm không hợp lệ")
        @jakarta.validation.constraints.Max(value = 2999, message = "Năm không hợp lệ")
        Integer periodYear,

        @Size(max = 500, message = "Ghi chú tối đa 500 ký tự")
        String note) {
}
