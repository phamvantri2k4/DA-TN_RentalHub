package rentalhub_be.mapper;

import org.springframework.stereotype.Component;
import rentalhub_be.dto.utility.UtilityBillResponse;
import rentalhub_be.entities.UtilityBill;

@Component
public class UtilityBillMapper {

    public UtilityBillResponse toResponse(UtilityBill bill) {
        return new UtilityBillResponse(
                bill.getId(),
                bill.getRoom().getId(),
                bill.getRoom().getName(),
                bill.getRoom().getHostel().getName(),
                bill.getPeriodMonth(),
                bill.getPeriodYear(),
                bill.getPreviousElectricityIndex(),
                bill.getCurrentElectricityIndex(),
                bill.getElectricityUnitPrice(),
                bill.getWaterUnitPrice(),
                bill.getTenantCount(),
                bill.getElectricityAmount(),
                bill.getWaterAmount(),
                bill.getTotalAmount(),
                bill.isNoChargeConfirmed(),
                bill.getCreatedAt(),
                bill.getUpdatedAt());
    }
}
