package rentalhub_be.mapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import org.springframework.stereotype.Component;
import rentalhub_be.common.constant.InvoiceStatus;
import rentalhub_be.common.util.InvoiceDueDateCalculator;
import rentalhub_be.common.util.InvoiceReference;
import rentalhub_be.dto.invoices.InvoiceContextResponse;
import rentalhub_be.dto.invoices.InvoiceDetailResponse;
import rentalhub_be.dto.invoices.InvoiceEmailInfo;
import rentalhub_be.dto.invoices.InvoicePaymentInfo;
import rentalhub_be.dto.invoices.InvoicePaymentRecordResponse;
import rentalhub_be.dto.invoices.InvoiceResponse;
import rentalhub_be.dto.utility.UtilityBillResponse;
import rentalhub_be.entities.Invoice;
import rentalhub_be.entities.RentalContract;
import rentalhub_be.entities.Room;
import rentalhub_be.entities.User;
import rentalhub_be.entities.UtilityBillPayment;

@Component
public class InvoiceMapper {

    private static final String EMAIL_STATUS_NOT_SENT = "NOT_SENT";

    /** Bản ghi tổng 0 chưa xác nhận: tiền đã chốt nhưng chưa đủ điều kiện phát hành. */
    public static boolean isZeroTotalUnconfirmed(UtilityBillResponse utilityBill) {
        return utilityBill != null
                && utilityBill.totalAmount() != null
                && utilityBill.totalAmount().compareTo(BigDecimal.ZERO) == 0
                && !utilityBill.noChargeConfirmed();
    }

    public InvoiceResponse toResponse(Invoice invoice) {
        RentalContract contract = invoice.getRentalContract();
        Room room = contract.getRoom();
        User renter = contract.getRenter();
        return new InvoiceResponse(
                invoice.getId(),
                contract.getId(),
                room.getId(),
                room.getName(),
                room.getHostel().getId(),
                room.getHostel().getName(),
                renter.getId(),
                renter.getFullName(),
                invoice.getBillingMonth(),
                invoice.getBillingYear(),
                invoice.getRentAmount(),
                invoice.getElectricityAmount(),
                invoice.getWaterAmount(),
                invoice.getTotalAmount(),
                invoice.getIssuedAt(),
                invoice.getDueDate().toLocalDate(),
                invoice.getStatus(),
                InvoiceStatus.PENDING_UTILITY.equals(invoice.getStatus()),
                invoice.getNote(),
                InvoiceReference.paymentReference(invoice.getId()),
                null,
                null,
                invoice.getCreatedAt(),
                invoice.getUpdatedAt());
    }

    public InvoiceContextResponse toContext(
            RentalContract contract,
            UtilityBillResponse utilityBill,
            Invoice existingInvoice,
            Integer periodMonth,
            Integer periodYear,
            LocalDate today) {
        Room room = contract.getRoom();
        User renter = contract.getRenter();
        BigDecimal rentAmount = existingInvoice != null
                ? existingInvoice.getRentAmount()
                : contract.getMonthlyPrice();

        BigDecimal electricityAmount = null;
        BigDecimal waterAmount = null;
        BigDecimal totalAmount = null;
        Long utilityBillId = null;
        boolean utilityCalculated = false;
        boolean noChargeConfirmed = false;

        if (utilityBill != null) {
            utilityCalculated = true;
            utilityBillId = utilityBill.id();
            noChargeConfirmed = utilityBill.noChargeConfirmed();
            electricityAmount = utilityBill.electricityAmount();
            waterAmount = utilityBill.waterAmount();
        }

        LocalDate dueDate;
        String dueDateSource;
        if (existingInvoice != null) {
            // Hạn và các khoản tiền đã chốt trên hóa đơn; không tính lại.
            dueDate = existingInvoice.getDueDate().toLocalDate();
            dueDateSource = resolveSnapshotSource(existingInvoice, contract);
            rentAmount = existingInvoice.getRentAmount();
            electricityAmount = existingInvoice.getElectricityAmount();
            waterAmount = existingInvoice.getWaterAmount();
            totalAmount = existingInvoice.getTotalAmount();
        } else {
            var calculated = InvoiceDueDateCalculator.calculate(
                    contract.getPaymentDueDay(), contract.getStartDate(),
                    periodYear, periodMonth);
            dueDate = calculated.dueDate();
            dueDateSource = calculated.source();
            if (utilityBill != null) {
                totalAmount = rentAmount.add(electricityAmount).add(waterAmount);
            }
        }

        return new InvoiceContextResponse(
                room.getId(),
                room.getName(),
                room.getHostel().getId(),
                room.getHostel().getName(),
                contract.getId(),
                contract.getStatus(),
                renter.getId(),
                renter.getFullName(),
                renter.getPhone(),
                renter.getEmail(),
                periodMonth,
                periodYear,
                rentAmount,
                electricityAmount,
                waterAmount,
                utilityBillId,
                utilityCalculated,
                noChargeConfirmed,
                totalAmount,
                dueDate,
                dueDateSource,
                existingInvoice == null ? null : existingInvoice.getId(),
                existingInvoice == null ? null : existingInvoice.getStatus());
    }

    public InvoiceDetailResponse toDetail(
            Invoice invoice, InvoicePaymentInfo payment, InvoiceEmailInfo invoiceEmail) {
        return toDetail(invoice, payment, invoiceEmail, BigDecimal.ZERO, invoice.getTotalAmount());
    }

    /** Bản detail kèm số đã trả/còn nợ tính từ ledger thanh toán SUCCESS. */
    public InvoiceDetailResponse toDetail(
            Invoice invoice,
            InvoicePaymentInfo payment,
            InvoiceEmailInfo invoiceEmail,
            BigDecimal paidAmount,
            BigDecimal remainingAmount) {
        RentalContract contract = invoice.getRentalContract();
        Room room = contract.getRoom();
        return new InvoiceDetailResponse(
                invoice.getId(),
                contract.getId(),
                room.getId(),
                room.getName(),
                room.getHostel().getId(),
                room.getHostel().getName(),
                room.getHostel().getAddress(),
                contract.getOwner().getFullName(),
                contract.getRenter().getId(),
                contract.getRenter().getFullName(),
                invoice.getBillingMonth(),
                invoice.getBillingYear(),
                invoice.getRentAmount(),
                invoice.getElectricityAmount(),
                invoice.getWaterAmount(),
                invoice.getTotalAmount(),
                invoice.getIssuedAt(),
                invoice.getDueDate().toLocalDate(),
                invoice.getStatus(),
                InvoiceStatus.PENDING_UTILITY.equals(invoice.getStatus()),
                invoice.getNote(),
                InvoiceReference.paymentReference(invoice.getId()),
                payment,
                invoiceEmail,
                invoice.getPaidAt(),
                paidAmount,
                remainingAmount,
                invoice.getCreatedAt(),
                invoice.getUpdatedAt());
    }

    public InvoiceEmailInfo toEmailInfo(Invoice invoice) {
        // Chưa có log email (hóa đơn chưa phát hành): NOT_SENT/0.
        return new InvoiceEmailInfo(EMAIL_STATUS_NOT_SENT, null, 0);
    }

    /** Một dòng lịch sử thanh toán cho UI. */
    public InvoicePaymentRecordResponse toPaymentRecord(UtilityBillPayment payment) {
        return new InvoicePaymentRecordResponse(
                payment.getId(),
                payment.getInvoice().getId(),
                payment.getPaidBy().getId(),
                payment.getPaidBy().getFullName(),
                payment.getAmount(),
                payment.getPaymentMethod(),
                payment.getStatus(),
                payment.getTransactionReference(),
                payment.getPaidAt(),
                payment.getCreatedAt(),
                payment.getNote());
    }

    private String resolveSnapshotSource(Invoice existingInvoice, RentalContract contract) {
        LocalDate snapshotDue = existingInvoice.getDueDate().toLocalDate();
        Integer paymentDueDay = contract.getPaymentDueDay();
        if (paymentDueDay != null) {
            int lastDay = YearMonth.from(snapshotDue).lengthOfMonth();
            LocalDate calculated = YearMonth.from(snapshotDue)
                    .atDay(Math.min(paymentDueDay, lastDay));
            if (calculated.equals(snapshotDue)) {
                return InvoiceDueDateCalculator.SOURCE_PAYMENT_DUE_DAY;
            }
        }
        if (contract.getStartDate().toLocalDate().equals(snapshotDue)) {
            return InvoiceDueDateCalculator.SOURCE_CONTRACT_START;
        }
        return InvoiceDueDateCalculator.SOURCE_START_DATE;
    }
}
