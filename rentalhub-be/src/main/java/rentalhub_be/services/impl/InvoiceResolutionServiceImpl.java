package rentalhub_be.services.impl;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rentalhub_be.common.constant.InvoiceStatus;
import rentalhub_be.common.constant.RentalContractStatus;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.common.util.InvoiceDueDateCalculator;
import rentalhub_be.dto.utility.UtilityBillResponse;
import rentalhub_be.entities.Invoice;
import rentalhub_be.entities.RentalContract;
import rentalhub_be.repository.InvoiceRepository;
import rentalhub_be.services.InvoiceEmailService;
import rentalhub_be.services.InvoiceResolutionService;
import rentalhub_be.services.UtilityBillService;

/**
 * Phát hành hóa đơn PENDING_UTILITY sau khi điện nước được lưu/xác nhận.
 * Email hóa đơn gửi sau commit để lỗi SMTP không rollback hóa đơn.
 */
@Service
public class InvoiceResolutionServiceImpl implements InvoiceResolutionService {

    private static final Logger logger =
            LoggerFactory.getLogger(InvoiceResolutionServiceImpl.class);

    private final InvoiceRepository invoiceRepository;
    private final UtilityBillService utilityBillService;
    private final InvoiceEmailService invoiceEmailService;
    private final Clock clock;

    public InvoiceResolutionServiceImpl(
            InvoiceRepository invoiceRepository,
            @Lazy UtilityBillService utilityBillService,
            InvoiceEmailService invoiceEmailService,
            Clock clock) {
        this.invoiceRepository = invoiceRepository;
        this.utilityBillService = utilityBillService;
        this.invoiceEmailService = invoiceEmailService;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void resolveForPeriod(Long roomId, int periodYear, int periodMonth) {
        Optional<Invoice> pending = invoiceRepository
                .findByRentalContract_Room_IdAndBillingYearAndBillingMonth(
                        roomId, periodYear, periodMonth)
                .filter(invoice -> InvoiceStatus.PENDING_UTILITY.equals(invoice.getStatus()));
        if (pending.isEmpty()) {
            return;
        }

        Invoice invoice = pending.get();
        RentalContract contract = invoice.getRentalContract();
        UtilityBillResponse utilityBill = utilityBillService.findBill(
                contract.getOwner().getId(), roomId, periodYear, periodMonth).orElse(null);
        if (utilityBill == null) {
            return;
        }

        BigDecimal total = contract.getMonthlyPrice()
                .add(utilityBill.electricityAmount())
                .add(utilityBill.waterAmount());
        boolean noCharge = utilityBill.totalAmount().compareTo(BigDecimal.ZERO) == 0;
        if (noCharge && !utilityBill.noChargeConfirmed()) {
            // Chưa xác nhận: hóa đơn tiếp tục chờ.
            return;
        }

        LocalDate today = LocalDate.now(clock);
        invoice.setIssuedAt(LocalDateTime.now(clock));
        invoice.setElectricityAmount(utilityBill.electricityAmount());
        invoice.setWaterAmount(utilityBill.waterAmount());
        invoice.setTotalAmount(total);
        invoice.setStatus(today.isAfter(invoice.getDueDate().toLocalDate())
                ? InvoiceStatus.OVERDUE : InvoiceStatus.UNPAID);
        invoice.setUpdatedAt(LocalDateTime.now(clock));
        Invoice saved = invoiceRepository.saveAndFlush(invoice);

        // Gửi email sau commit; lỗi SMTP không làm mất hóa đơn.
        Invoice issuedInvoice = saved;
        if (org.springframework.transaction.support.TransactionSynchronizationManager
                .isSynchronizationActive()) {
            org.springframework.transaction.support.TransactionSynchronizationManager
                    .registerSynchronization(
                            new org.springframework.transaction.support.TransactionSynchronization() {
                                @Override
                                public void afterCommit() {
                                    sendQuietly(issuedInvoice);
                                }
                            });
        } else {
            sendQuietly(issuedInvoice);
        }
        logger.info("[Invoice] Đã phát hành hóa đơn {} sau khi có điện nước.", saved.getId());
    }

    private void sendQuietly(Invoice issuedInvoice) {
        try {
            invoiceEmailService.sendInvoiceIssuedEmail(
                    issuedInvoice, LocalDateTime.now(clock));
        } catch (RuntimeException exception) {
            logger.error("[Invoice] Gửi email hóa đơn {} sau commit lỗi.",
                    issuedInvoice.getId(), exception);
        }
    }

    @Override
    @Transactional
    public Invoice resolvePendingForEndedContract(Invoice invoice, RentalContract contract) {
        if (!InvoiceStatus.PENDING_UTILITY.equals(invoice.getStatus())) {
            return invoice;
        }
        if (!RentalContractStatus.COMPLETED.equals(contract.getStatus())
                && !RentalContractStatus.TERMINATED.equals(contract.getStatus())) {
            return invoice;
        }

        // Kỳ cuối của hợp đồng đã kết thúc: phát hành với phí điện nước 0.
        invoice.setIssuedAt(LocalDateTime.now(clock));
        invoice.setElectricityAmount(BigDecimal.ZERO);
        invoice.setWaterAmount(BigDecimal.ZERO);
        invoice.setTotalAmount(invoice.getRentAmount());
        invoice.setStatus(InvoiceStatus.UNPAID);
        invoice.setUpdatedAt(LocalDateTime.now(clock));
        Invoice saved = invoiceRepository.saveAndFlush(invoice);
        logger.info("[Invoice] Hợp đồng {} đã kết thúc: phát hành kỳ cuối {}.",
                contract.getId(), saved.getId());
        return saved;
    }
}
