package rentalhub_be.services.impl;

import tools.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;
import rentalhub_be.common.constant.InvoiceStatus;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.common.util.InvoiceReference;
import rentalhub_be.common.util.SePayTransactionParser;
import rentalhub_be.common.util.VietQrBankBin;
import rentalhub_be.common.util.VietQrGenerator;
import rentalhub_be.dto.invoices.PaymentQrResponse;
import rentalhub_be.dto.invoices.RecordPaymentRequest;
import rentalhub_be.dto.sepay.SePayTransaction;
import rentalhub_be.entities.Invoice;
import rentalhub_be.entities.RentalContract;
import rentalhub_be.entities.UserBankAccount;
import rentalhub_be.repository.InvoiceRepository;
import rentalhub_be.services.InvoiceService;
import rentalhub_be.services.SePayPaymentService;
import rentalhub_be.services.UserBankAccountService;

/**
 * Tích hợp SePay cho thanh toán QR hóa đơn:
 * <ul>
 *   <li>QR: ảnh VietQR tĩnh từ img.vietqr.io với số tiền còn nợ + nội dung
 *       INV{id}; tiền về thẳng tài khoản chủ trọ, không qua trung gian.</li>
 *   <li>Đối soát: khớp giao dịch tiền vào theo mã INV{id} trong nội dung và
 *       số tài khoản nhận, ghi nhận qua InvoiceService.recordPayment — tái sử
 *       dụng toàn bộ validate + khóa hàng + ledger của Feature 13.</li>
 *   <li>Chống trùng: TransactionReference = SEPAY-{sepayId} (unique); webhook
 *       gửi lại hoặc poll trùng đều bị chặn ở tầng DB, bắt lỗi và bỏ qua.</li>
 * </ul>
 */
@Service
public class SePayPaymentServiceImpl implements SePayPaymentService {

    private static final Logger logger = LoggerFactory.getLogger(SePayPaymentServiceImpl.class);
    private static final String SEPAY_REFERENCE_PREFIX = "SEPAY-";
    /** QR chỉ hướng dẫn; khớp giao dịch theo mã INV nên cho phép lệch nhẹ. */
    private static final BigDecimal AMOUNT_TOLERANCE = new BigDecimal("1000");

    private final InvoiceService invoiceService;
    private final InvoiceRepository invoiceRepository;
    private final UserBankAccountService userBankAccountService;
    private final RestTemplate restTemplate;
    private final String transactionsUrl;
    private final String apiToken;
    private final boolean pollEnabled;

    public SePayPaymentServiceImpl(
            InvoiceService invoiceService,
            InvoiceRepository invoiceRepository,
            UserBankAccountService userBankAccountService,
            @Value("${app.sepay.api-token:}") String apiToken,
            @Value("${app.sepay.transactions-url:https://userapi-sandbox.sepay.vn/v2/transactions?per_page=100}") String transactionsUrl,
            @Value("${app.sepay.poll-enabled:false}") boolean pollEnabled) {
        this.invoiceService = invoiceService;
        this.invoiceRepository = invoiceRepository;
        this.userBankAccountService = userBankAccountService;
        this.restTemplate = new RestTemplate();
        this.apiToken = apiToken;
        this.transactionsUrl = transactionsUrl;
        this.pollEnabled = pollEnabled;
    }

    @Override
    @Transactional(readOnly = true)
    public PaymentQrResponse createPaymentQr(Long userId, Long invoiceId) {
        Invoice invoice = invoiceRepository.findWithContractById(invoiceId)
                .orElseThrow(() -> new AppException(ErrorCode.INVOICE_NOT_FOUND,
                        "Không tìm thấy hóa đơn.", org.springframework.http.HttpStatus.NOT_FOUND));
        RentalContractAccess.checkViewer(invoice, userId);
        String status = invoice.getStatus();
        if (!InvoiceStatus.UNPAID.equals(status) && !InvoiceStatus.OVERDUE.equals(status)) {
            throw new AppException(ErrorCode.INVOICE_STATUS_UPDATE_CONFLICT,
                    "Hóa đơn này không ở trạng thái có thể thanh toán.",
                    org.springframework.http.HttpStatus.CONFLICT);
        }

        UserBankAccount bank = userBankAccountService
                .readDefaultBankAccount(invoice.getRentalContract().getOwner().getId())
                .orElseThrow(() -> new AppException(ErrorCode.PAYMENT_INVALID_METHOD,
                        "Chủ trọ chưa cấu hình tài khoản nhận tiền.",
                        org.springframework.http.HttpStatus.CONFLICT));

        BigDecimal paid = invoiceService.paidAmountOf(invoice);
        BigDecimal remaining = (invoice.getTotalAmount() != null
                ? invoice.getTotalAmount() : BigDecimal.ZERO)
                .subtract(paid).max(BigDecimal.ZERO);
        BigDecimal amount = remaining.compareTo(BigDecimal.ZERO) > 0
                ? remaining : (invoice.getTotalAmount() != null
                        ? invoice.getTotalAmount() : BigDecimal.ZERO);
        String content = InvoiceReference.paymentReference(invoiceId);

        // Gọi VietQR API v2 để lấy PNG base64 thật (có amount + addInfo cố định trong QR payload).
        String qrImageUrl = fetchVietQrPng(bank.getBankId(), bank.getBankAccountNo(),
                amount, content, bank.getBankAccountName());

        return new PaymentQrResponse(
                qrImageUrl,
                bank.getBankName() != null ? bank.getBankName() : bank.getBankId(),
                bank.getBankAccountNo(),
                bank.getBankAccountName(),
                amount,
                content,
                "Quét QR bằng app ngân hàng; số tiền " + amount.toPlainString() 
                        + "đ và nội dung CK " + content 
                        + " đã được nhúng cố định trong mã.");
    }

    /**
     * Gọi VietQR API v2 (JSON) lấy PNG base64 thật — amount + addInfo nhúng cố định,
     * người quét không sửa được. Fallback về URL SVG nếu API lỗi.
     */
    private String fetchVietQrPng(String bankId, String accountNo,
            BigDecimal amount, String addInfo, String accountName) {
        Optional<String> bin = VietQrBankBin.find(bankId);
        if (bin.isEmpty()) {
            logger.warn("[VietQR] Ngân hàng '{}' không có BIN, dùng URL fallback.", bankId);
            return fallbackVietQrUrl(bankId, accountNo, amount, addInfo);
        }
        try {
            String url = "https://api.vietqr.io/v2/generate";
            var body = java.util.Map.of(
                    "accountNo", accountNo,
                    "accountName", accountName != null ? accountName : "",
                    "acqId", bin.get(),
                    "amount", amount.setScale(0, RoundingMode.HALF_UP).toPlainString(),
                    "addInfo", addInfo,
                    "format", "text",
                    "template", "compact"
            );
            var headers = new HttpHeaders();
            headers.setContentType(org.springframework.http.MediaType.APPLICATION_JSON);
            headers.set("x-client-id", "rentalhub");
            headers.set("x-api-key", "rentalhub");
            var request = new HttpEntity<>(body, headers);
            ResponseEntity<JsonNode> resp = restTemplate.exchange(
                    url, HttpMethod.POST, request, JsonNode.class);
            if (resp.getStatusCode().is2xxSuccessful() && resp.getBody() != null) {
                JsonNode data = resp.getBody().path("data");
                String b64 = data.path("qrDataURL").asText(null);
                if (b64 != null && b64.startsWith("data:image")) {
                    return b64;
                }
                b64 = data.path("qrCode").asText(null);
                if (b64 != null && !b64.isBlank()) {
                    return "data:image/png;base64," + b64;
                }
            }
        } catch (Exception e) {
            logger.warn("[VietQR] Gọi API v2 lỗi, sinh QR cục bộ: {}", e.getMessage());
        }
        try {
            // Fallback offline: tự dựng payload EMVCo, vẫn khóa amount + nội dung.
            return VietQrGenerator.generateQrPngBase64(bankId, accountNo, amount, addInfo);
        } catch (RuntimeException e) {
            logger.warn("[VietQR] Sinh QR cục bộ lỗi, dùng URL fallback: {}", e.getMessage());
            return fallbackVietQrUrl(bankId, accountNo, amount, addInfo);
        }
    }

    private String fallbackVietQrUrl(String bankId, String accountNo,
            BigDecimal amount, String addInfo) {
        return String.format("https://img.vietqr.io/image/%s-%s-%s-compact.png?addInfo=%s",
                bankId, accountNo, amount.setScale(0, RoundingMode.HALF_UP).toPlainString(),
                addInfo);
    }

    @Override
    public int reconcileTransactions(List<SePayTransaction> transactions) {
        int recorded = 0;
        for (SePayTransaction transaction : transactions) {
            try {
                if (reconcileSingle(transaction)) {
                    recorded++;
                }
            } catch (RuntimeException exception) {
                // Lỗi một giao dịch không dừng loạt; ghi log để đối soát tay.
                logger.error("[SePay] Đối soát giao dịch {} lỗi.",
                        transaction.sepayId(), exception);
            }
        }
        return recorded;
    }

    /** Đúng một giao dịch; trả về true nếu ghi nhận được payment. */
    private boolean reconcileSingle(SePayTransaction transaction) {
        if (transaction.amountIn() == null
                || transaction.amountIn().compareTo(BigDecimal.ZERO) <= 0) {
            return false;
        }
        String reference = SEPAY_REFERENCE_PREFIX + transaction.sepayId();
        if (invoiceService.transactionReferenceExists(reference)) {
            // Webhook gửi lại / poll trùng: idempotent, bỏ qua.
            return false;
        }

        OptionalLong invoiceIdMatch = InvoiceReference.extractInvoiceId(transaction.content());
        if (invoiceIdMatch.isEmpty()) {
            logger.info("[SePay] Giao dịch {} không chứa mã hóa đơn, bỏ qua (nội dung: {}).",
                    transaction.sepayId(), transaction.content());
            return false;
        }
        long invoiceId = invoiceIdMatch.getAsLong();
        Invoice invoice = invoiceRepository.findWithContractById(invoiceId).orElse(null);
        if (invoice == null) {
            logger.warn("[SePay] Giao dịch {} trỏ tới hóa đơn {} không tồn tại.",
                    transaction.sepayId(), invoiceId);
            return false;
        }

        BigDecimal remaining = invoice.getTotalAmount() != null
                ? invoice.getTotalAmount().subtract(invoiceService.paidAmountOf(invoice))
                        .max(BigDecimal.ZERO)
                : BigDecimal.ZERO;

        // Ghi nhận đúng số tiền chuyển (tối đa phần còn nợ): chuyển thiếu →
        // ghi phần thiếu + hóa đơn còn nợ; chuyển dư → chỉ ghi phần nợ.
        BigDecimal amountIn = transaction.amountIn().max(BigDecimal.ZERO);
        if (remaining.compareTo(BigDecimal.ZERO) <= 0) {
            logger.info("[SePay] Hóa đơn {} đã đủ tiền; bỏ qua giao dịch {}.",
                    invoiceId, transaction.sepayId());
            return false;
        }
        BigDecimal amountToRecord = amountIn.min(remaining);
        if (amountIn.compareTo(remaining.subtract(AMOUNT_TOLERANCE)) < 0) {
            logger.warn("[SePay] Giao dịch {} chuyển {} {} cho hóa đơn {} (cần {}); "
                    + "chỉ ghi nhận phần đã trả, hóa đơn còn thiếu.",
                    transaction.sepayId(), amountIn, "đ", invoiceId, remaining);
        } else if (amountIn.compareTo(remaining.add(AMOUNT_TOLERANCE)) > 0) {
            logger.warn("[SePay] Giao dịch {} vượt nợ còn lại của hóa đơn {}; chỉ ghi nhận phần nợ.",
                    transaction.sepayId(), invoiceId);
        }

        RecordPaymentRequest request = new RecordPaymentRequest(
                amountToRecord,
                "BANK_TRANSFER",
                transaction.transactionDate() != null
                        ? transaction.transactionDate().toLocalDate() : LocalDate.now(),
                "SePay: " + (transaction.content() == null ? "" : transaction.content()),
                reference);
        try {
            invoiceService.recordPayment(
                    invoice.getRentalContract().getOwner().getId(), invoiceId, request);
            logger.info("[SePay] Đã ghi nhận {}đ cho hóa đơn {} từ giao dịch {}.",
                    amountToRecord, invoiceId, transaction.sepayId());
            return true;
        } catch (AppException exception) {
            // Trùng mã (đồng thời) hoặc trạng thái đổi: idempotent, bỏ qua.
            logger.warn("[SePay] Không ghi nhận được giao dịch {} cho hóa đơn {}: {} {}",
                    transaction.sepayId(), invoiceId,
                    exception.getErrorCode(), exception.getMessage());
            return false;
        }
    }

    @Override
    public int pollAndReconcile() {
        if (!pollEnabled || apiToken == null || apiToken.isBlank()) {
            return 0;
        }
        HttpHeaders headers = new HttpHeaders();
        headers.set("Authorization", "Bearer " + apiToken);
        ResponseEntity<JsonNode> response = restTemplate.exchange(
                transactionsUrl, HttpMethod.GET, new HttpEntity<>(headers), JsonNode.class);
        JsonNode body = response.getBody();
        JsonNode data = body == null ? null : body.path("data");
        if (data == null || !data.isArray() || data.isEmpty()) {
            return 0;
        }
        List<SePayTransaction> transactions = new ArrayList<>();
        for (JsonNode item : data) {
            transactions.add(SePayTransactionParser.fromApiV2(item));
        }
        return reconcileTransactions(transactions);
    }

    /** Kiểm tra người xem là chủ trọ hoặc người thuê của hợp đồng. */
    private static final class RentalContractAccess {
        private RentalContractAccess() {
        }

        static void checkViewer(Invoice invoice, Long userId) {
            RentalContract contract = invoice.getRentalContract();
            boolean isRenter = contract.getRenter().getId().equals(userId);
            boolean isOwner = contract.getOwner().getId().equals(userId);
            if (!isRenter && !isOwner) {
                throw new AppException(ErrorCode.INVOICE_ACCESS_DENIED,
                        "Bạn không có quyền xem QR thanh toán của hóa đơn này.",
                        org.springframework.http.HttpStatus.FORBIDDEN);
            }
        }
    }
}
