package rentalhub_be.common.util;

import tools.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.UUID;
import rentalhub_be.dto.sepay.SePayTransaction;

/**
 * Chuẩn hóa payload SePay về {@link SePayTransaction}: webhook dùng camelCase
 * (transferAmount, content...), API danh sách giao dịch dùng snake_case
 * (amount_in, transaction_content...).
 */
public final class SePayTransactionParser {

    private static final DateTimeFormatter SEPAY_DATE_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private SePayTransactionParser() {
    }

    /** Payload webhook SePay. */
    public static SePayTransaction fromWebhook(JsonNode payload) {
        String transferType = payload.path("transferType").asText("");
        BigDecimal amountIn = "in".equalsIgnoreCase(transferType)
                ? decimalOf(payload.path("transferAmount"))
                : BigDecimal.ZERO;
        return new SePayTransaction(
                payload.path("id").asLong(0),
                amountIn,
                payload.path("content").asText(""),
                payload.path("referenceCode").asText(null),
                dateOf(payload.path("transactionDate")),
                payload.path("gateway").asText(null),
                payload.path("accountNumber").asText(null));
    }

    /** Một phần tử trong API SePay v2 (/v2/transactions): id là UUID. */
    public static SePayTransaction fromApiV2(JsonNode item) {
        return new SePayTransaction(
                uuidSeeds(item.path("id").asText(null)),
                decimalOf(item.path("amount_in")),
                item.path("transaction_content").asText(""),
                item.path("reference_number").asText(null),
                dateOf(item.path("transaction_date")),
                item.path("bank_brand_name").asText(null),
                item.path("account_number").asText(null));
    }

    /**
     * API v2 dùng UUID; rút 63 bit dưới của UUID làm khóa chống trùng ổn định
     * (cùng một giao dịch luôn sinh cùng một số, không phụ thuộc lần poll).
     */
    private static Long uuidSeeds(String uuid) {
        if (uuid == null || uuid.isBlank()) {
            return null;
        }
        try {
            UUID id = UUID.fromString(uuid);
            return id.getMostSignificantBits() & Long.MAX_VALUE;
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private static LocalDateTime dateOf(JsonNode node) {
        String rawDate = node.asText(null);
        if (rawDate == null || rawDate.isBlank()) {
            return null;
        }
        try {
            return LocalDateTime.parse(rawDate, SEPAY_DATE_FORMAT);
        } catch (RuntimeException ignored) {
            try {
                return LocalDateTime.parse(rawDate);
            } catch (RuntimeException ignoredIso) {
                // Định dạng bất thường: để null, recordPayment dùng ngày hiện tại.
                return null;
            }
        }
    }

    private static BigDecimal decimalOf(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return BigDecimal.ZERO;
        }
        try {
            return new BigDecimal(node.asText("0"));
        } catch (NumberFormatException ignored) {
            return BigDecimal.ZERO;
        }
    }
}
