package rentalhub_be.controllers;

import tools.jackson.databind.JsonNode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import rentalhub_be.common.util.SePayTransactionParser;
import rentalhub_be.dto.sepay.SePayTransaction;
import rentalhub_be.services.SePayPaymentService;

/**
 * Webhook nhận biến động giao dịch từ SePay. Endpoint public (permitAll trong
 * SecurityConfig) — bảo mật bằng SePay API Key header và trạng thái thành công
 * được trả về đúng định dạng SePay yêu cầu.
 */
@RestController
@RequestMapping("/api/webhooks/sepay")
public class SePayWebhookController {

    private static final Logger logger = LoggerFactory.getLogger(SePayWebhookController.class);

    private final SePayPaymentService sePayPaymentService;
    private final String expectedApiKey;

    public SePayWebhookController(
            SePayPaymentService sePayPaymentService,
            @Value("${app.sepay.webhook-api-key:}") String webhookApiKey) {
        this.sePayPaymentService = sePayPaymentService;
        this.expectedApiKey = webhookApiKey;
    }

    /**
     * SePay bắn POST khi có giao dịch. Trả 200 + {"success": true} để SePay
     * tính là thành công; sai API key trả 401; chưa cấu hình key trả 503.
     */
    @PostMapping
    public ResponseEntity<Map<String, Boolean>> handleWebhook(
            @RequestBody(required = false) JsonNode payload,
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        if (expectedApiKey == null || expectedApiKey.isBlank()) {
            // Fail-closed: thiếu cấu hình thì không được cho ai gọi webhook.
            logger.error("[SePay] Chưa cấu hình app.sepay.webhook-api-key, từ chối webhook.");
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("success", false));
        }
        if (!matchesApiKey(authorization)) {
            logger.warn("[SePay] Webhook sai API key, bỏ qua.");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("success", false));
        }
        if (payload == null || payload.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("success", false));
        }

        SePayTransaction transaction = SePayTransactionParser.fromWebhook(payload);
        if (transaction.sepayId() == null || transaction.sepayId() <= 0) {
            logger.warn("[SePay] Webhook thiếu id giao dịch hợp lệ, bỏ qua.");
            return ResponseEntity.badRequest().body(Map.of("success", false));
        }
        int recorded = sePayPaymentService.reconcileTransactions(List.of(transaction));
        logger.info("[SePay] Webhook giao dịch {} xử lý xong, ghi nhận {}.",
                transaction.sepayId(), recorded);
        return ResponseEntity.ok(Map.of("success", true));
    }

    private boolean matchesApiKey(String authorization) {
        if (authorization == null) {
            return false;
        }
        byte[] expected = ("Apikey " + expectedApiKey).getBytes(StandardCharsets.UTF_8);
        byte[] actual = authorization.getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expected, actual);
    }
}
