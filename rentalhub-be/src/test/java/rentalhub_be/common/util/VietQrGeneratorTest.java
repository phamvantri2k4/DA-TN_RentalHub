package rentalhub_be.common.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/** Kiểm tra payload EMVCo do VietQrGenerator sinh ra có nhúng amount + content cố định. */
class VietQrGeneratorTest {

    @Test
    void generate_returnsPngDataUri() {
        String qr = VietQrGenerator.generateQrPngBase64(
                "VCB", "1017588888", new BigDecimal("3325000"), "INV123");

        assertNotNull(qr);
        assertTrue(qr.startsWith("data:image/png;base64,"),
                "QR phải là PNG base64 data URI, nhận được: " + qr.substring(0, 30));
        // PNG header "\x89PNG" khi base64 luôn bắt đầu bằng "iVBOR".
        assertTrue(qr.substring("data:image/png;base64,".length()).startsWith("iVBOR"));
    }

    @Test
    void emvPayload_containsAmountAndContent() throws Exception {
        // Tái tạo đúng phần payload mà generator build (qua reflection vào method private).
        var m = VietQrGenerator.class.getDeclaredMethod(
                "buildEmvPayload", String.class, String.class, BigDecimal.class, String.class);
        m.setAccessible(true);
        String payload = (String) m.invoke(null,
                "VCB", "1017588888", new BigDecimal("3325000"), "INV123");

        // Field 54 = số tiền CỐ ĐỊNH trong QR.
        assertTrue(payload.contains("54073325000"),
                "Payload phải chứa field 54 amount=3325000. Actual: " + payload);
        // Field 62 sub-tag 08 = nội dung CK INV123.
        assertTrue(payload.contains("0806INV123"),
                "Payload phải chứa addInfo=INV123. Actual: " + payload);
        // Template VietQR + BIN Vietcombank (970436) + stk — app nhận ra ngân hàng.
        assertTrue(payload.contains("A000000727"),
                "Payload phải dùng template A000000727. Actual: " + payload);
        assertTrue(payload.contains("9704361017588888"),
                "Payload phải chứa BIN 970436 nối stk. Actual: " + payload);
        // Tài khoản nhận.
        assertTrue(payload.contains("1017588888"));
        // CRC luôn ở cuối với tag 63.
        assertTrue(payload.matches("(?s).*6304[0-9A-F]{4}$"));
    }

    @Test
    void zeroAmount_omitsField54() throws Exception {
        var m = VietQrGenerator.class.getDeclaredMethod(
                "buildEmvPayload", String.class, String.class, BigDecimal.class, String.class);
        m.setAccessible(true);
        String payload = (String) m.invoke(null,
                "VCB", "1017588888", BigDecimal.ZERO, "INV123");

        assertEquals(false, payload.contains("540"),
                "Không được có field 54 khi amount = 0");
    }

    @Test
    void emvPayload_usesCorrectBinForMbbank() throws Exception {
        var m = VietQrGenerator.class.getDeclaredMethod(
                "buildEmvPayload", String.class, String.class, BigDecimal.class, String.class);
        m.setAccessible(true);
        String payload = (String) m.invoke(null,
                "MB", "0123456789", new BigDecimal("100000"), "INV9");

        assertTrue(payload.contains("9704220123456789"),
                "MB phải dùng BIN 970422. Actual: " + payload);
    }

    /**
     * Xuất payload EMV + ảnh PNG base64 ra file temp để giải mã bằng jsQR
     * (xác minh độc lập ngoài JVM, giống cách app ngân hàng đọc QR).
     */
    @Test
    void dumpPayloadAndPngForExternalDecode() throws Exception {
        String qr = VietQrGenerator.generateQrPngBase64(
                "VCB", "1017588888", new BigDecimal("3325000"), "INV123");
        java.nio.file.Files.writeString(
                java.nio.file.Path.of(System.getenv("TEMP"), "qr.png.b64"),
                qr.substring("data:image/png;base64,".length()));

        var m = VietQrGenerator.class.getDeclaredMethod(
                "buildEmvPayload", String.class, String.class, BigDecimal.class, String.class);
        m.setAccessible(true);
        String payload = (String) m.invoke(null,
                "VCB", "1017588888", new BigDecimal("3325000"), "INV123");
        java.nio.file.Files.writeString(
                java.nio.file.Path.of(System.getenv("TEMP"), "emv_payload.txt"), payload);
    }
}
