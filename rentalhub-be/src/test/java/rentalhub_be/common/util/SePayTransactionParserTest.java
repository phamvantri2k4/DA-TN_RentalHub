package rentalhub_be.common.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import rentalhub_be.dto.sepay.SePayTransaction;

class SePayTransactionParserTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void parsesIncomingWebhook() throws Exception {
        JsonNode payload = objectMapper.readTree("""
                {"id":45664,"transferType":"in","transferAmount":2850000,
                 "content":"INV3 chuyen tien","referenceCode":"FT2401",
                 "transactionDate":"2026-11-06 15:09:51",
                 "gateway":"Vietcombank","accountNumber":"1017588888"}
                """);

        SePayTransaction transaction = SePayTransactionParser.fromWebhook(payload);

        assertEquals(45664L, transaction.sepayId());
        assertEquals(0, transaction.amountIn().compareTo(new BigDecimal("2850000")));
        assertEquals("INV3 chuyen tien", transaction.content());
        assertEquals("FT2401", transaction.referenceNumber());
        assertEquals(LocalDateTime.of(2026, 11, 6, 15, 9, 51),
                transaction.transactionDate());
        assertEquals("Vietcombank", transaction.bankName());
        assertEquals("1017588888", transaction.accountNumber());
    }

    @Test
    void outgoingWebhookHasZeroAmount() throws Exception {
        JsonNode payload = objectMapper.readTree("""
                {"id":1,"transferType":"out","transferAmount":1000,"content":"INV3"}
                """);

        SePayTransaction transaction = SePayTransactionParser.fromWebhook(payload);

        assertEquals(0, transaction.amountIn().compareTo(BigDecimal.ZERO));
    }

    @Test
    void parsesApiV2TransactionWithUuidId() throws Exception {
        JsonNode item = objectMapper.readTree("""
                {"id":"9b930bb6-d9bf-11f1-8895-0afffe87053b",
                 "amount_in":500000,"transaction_content":"INV7",
                 "reference_number":"SB4494FA3D1CD3",
                 "transaction_date":"2026-11-06 15:53:59",
                 "bank_brand_name":"Vietcombank","account_number":"0000000001"}
                """);

        SePayTransaction transaction = SePayTransactionParser.fromApiV2(item);

        long expectedId = UUID.fromString("9b930bb6-d9bf-11f1-8895-0afffe87053b")
                .getMostSignificantBits() & Long.MAX_VALUE;
        assertEquals(expectedId, transaction.sepayId());
        assertEquals(0, transaction.amountIn().compareTo(new BigDecimal("500000")));
        assertEquals("INV7", transaction.content());
        assertEquals("Vietcombank", transaction.bankName());
    }

    @Test
    void apiV2UuidMapsToStableSePayId() throws Exception {
        JsonNode item = objectMapper.readTree("""
                {"id":"9b930bb6-d9bf-11f1-8895-0afffe87053b","amount_in":1000,
                 "transaction_content":"INV7","transaction_date":"2026-11-06 15:53:59"}
                """);

        Long first = SePayTransactionParser.fromApiV2(item).sepayId();
        Long second = SePayTransactionParser.fromApiV2(item).sepayId();

        assertEquals(first, second);
    }

    @Test
    void invalidDateBecomesNullInsteadOfFailing() throws Exception {
        JsonNode payload = objectMapper.readTree("""
                {"id":2,"transferType":"in","transferAmount":1000,
                 "content":"INV3","transactionDate":"not-a-date"}
                """);

        assertNull(SePayTransactionParser.fromWebhook(payload).transactionDate());
    }

    @Test
    void missingTransactionIdGetsPositiveStableId() {
        SePayTransaction transaction = new SePayTransaction(
                null, BigDecimal.ONE, "INV3", null, null, null, null);

        // Id null được thay bằng số dương trong record — không NPE khi ghép reference.
        assertTrue(transaction.sepayId() > 0);
    }
}
