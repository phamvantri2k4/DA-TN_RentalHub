package rentalhub_be.common.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class InvoiceReferenceTest {

    @Test
    void buildsPaymentReference() {
        assertEquals("INV3", InvoiceReference.paymentReference(3L));
    }

    @Test
    void extractsInvoiceIdFromTransferContent() {
        assertEquals(123L, InvoiceReference.extractInvoiceId("CK INV123 tien phong").getAsLong());
        assertEquals(9L, InvoiceReference.extractInvoiceId("inv9").getAsLong());
    }

    @Test
    void returnsEmptyWhenNoValidReference() {
        assertTrue(InvoiceReference.extractInvoiceId(null).isEmpty());
        assertTrue(InvoiceReference.extractInvoiceId("khong co ma").isEmpty());
        assertTrue(InvoiceReference.extractInvoiceId("INV").isEmpty());
        assertTrue(InvoiceReference.extractInvoiceId("INV999999999999999999999999").isEmpty());
    }
}
