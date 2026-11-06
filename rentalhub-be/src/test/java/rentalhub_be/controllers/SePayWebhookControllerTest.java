package rentalhub_be.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import rentalhub_be.services.SePayPaymentService;

class SePayWebhookControllerTest {

    private static final String KEY = "test-key";
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final SePayPaymentService service = mock(SePayPaymentService.class);

    private JsonNode validPayload() throws Exception {
        return objectMapper.readTree("""
                {"id":45664,"transferType":"in","transferAmount":2850000,
                 "content":"INV3","transactionDate":"2026-11-06 15:09:51"}
                """);
    }

    @Test
    void missingConfiguredKey_failsClosed() throws Exception {
        SePayWebhookController controller = new SePayWebhookController(service, " ");

        ResponseEntity<Map<String, Boolean>> response =
                controller.handleWebhook(validPayload(), "Apikey bat-ky");

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, response.getStatusCode());
        assertFalse(response.getBody().get("success"));
        verifyNoInteractions(service);
    }

    @Test
    void wrongKey_returnsUnauthorized() throws Exception {
        SePayWebhookController controller = new SePayWebhookController(service, KEY);

        ResponseEntity<Map<String, Boolean>> response =
                controller.handleWebhook(validPayload(), "Apikey sai");

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        assertFalse(response.getBody().get("success"));
        verifyNoInteractions(service);
    }

    @Test
    void validKey_reconcilesTransaction() throws Exception {
        SePayWebhookController controller = new SePayWebhookController(service, KEY);
        when(service.reconcileTransactions(anyList())).thenReturn(1);

        ResponseEntity<Map<String, Boolean>> response =
                controller.handleWebhook(validPayload(), "Apikey " + KEY);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertTrue(response.getBody().get("success"));
        verify(service).reconcileTransactions(anyList());
    }

    @Test
    void missingTransactionId_returnsBadRequest() throws Exception {
        SePayWebhookController controller = new SePayWebhookController(service, KEY);
        JsonNode payload = objectMapper.readTree("""
                {"transferType":"in","transferAmount":1000,"content":"INV3"}
                """);

        ResponseEntity<Map<String, Boolean>> response =
                controller.handleWebhook(payload, "Apikey " + KEY);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertFalse(response.getBody().get("success"));
        verifyNoInteractions(service);
    }
}
