package rentalhub_be.common.util;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

/**
 * Sinh mã QR VietQR theo chuẩn EMVCo với số tiền và nội dung CỐ ĐỊNH trong payload.
 * Trả về base64 PNG để hiển thị trên UI + app ngân hàng đọc chính xác amount/content.
 */
public final class VietQrGenerator {

    private static final int QR_SIZE_PX = 300;
    private static final String VIETQR_BIN_PREFIX = "970"; // BIN prefix NAPAS

    private VietQrGenerator() {}

    /**
     * Tạo QR code PNG base64 cho thanh toán hóa đơn.
     * 
     * @param bankId      Mã BIN ngân hàng (VD: VCB, ICB, TPB...)
     * @param accountNo   Số tài khoản nhận
     * @param amount      Số tiền (VND, >= 1000)
     * @param content     Nội dung CK (INV{id})
     * @return data:image/png;base64,...
     */
    public static String generateQrPngBase64(String bankId, String accountNo, 
            BigDecimal amount, String content) {
        String emvPayload = buildEmvPayload(bankId, accountNo, amount, content);
        try {
            Map<EncodeHintType, Object> hints = new HashMap<>();
            hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
            hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
            hints.put(EncodeHintType.MARGIN, 1);

            QRCodeWriter writer = new QRCodeWriter();
            var matrix = writer.encode(emvPayload, BarcodeFormat.QR_CODE, 
                    QR_SIZE_PX, QR_SIZE_PX, hints);

            ByteArrayOutputStream pngOut = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(matrix, "PNG", pngOut);
            byte[] pngBytes = pngOut.toByteArray();
            String base64 = Base64.getEncoder().encodeToString(pngBytes);
            
            return "data:image/png;base64," + base64;
        } catch (Exception e) {
            throw new RuntimeException("Không sinh được QR code: " + e.getMessage(), e);
        }
    }

    /**
     * Xây dựng chuỗi EMVCo payload theo chuẩn VietQR với amount (field 54) 
     * và addInfo (field 62).
     */
    private static String buildEmvPayload(String bankId, String accountNo, 
            BigDecimal amount, String content) {
        StringBuilder sb = new StringBuilder();
        
        // Field 00: Payload Format Indicator
        appendTlv(sb, "00", "01");
        
        // Field 01: Point of Initiation (dynamic QR — có amount, giống vietqr.io)
        appendTlv(sb, "01", "11");
        
        // Field 38: Merchant Account Information theo đúng chuẩn VietQR/NAPAS:
        // 00 = template A000000727, 01 = BIN(6)+stk, 02 = QRIBFTTA (lĩnh vực thanh toán).
        String merchantAcct = buildMerchantAccountField(bankId, accountNo);
        appendTlv(sb, "38", merchantAcct);
        
        // Field 52: MCC — vietqr.io không dùng tới, bỏ để payload giống hệt cấu trúc họ.
        
        // Field 53: Transaction Currency (704 = VND)
        appendTlv(sb, "53", "704");
        
        // Field 54: Amount (CỐ ĐỊNH trong QR!)
        if (amount != null && amount.compareTo(BigDecimal.ZERO) > 0) {
            String amountStr = amount.toBigInteger().toString(); // VND, no decimals
            appendTlv(sb, "54", amountStr);
        }
        
        // Field 58: Country Code
        appendTlv(sb, "58", "VN");
        
        // Field 62: Additional Data (chứa field 62/08 = addInfo/nội dung CK)
        String additionalData = buildAdditionalData(content);
        appendTlv(sb, "62", additionalData);
        
        // Field 63: CRC (checksum) - tính sau
        appendTlv(sb, "63", "0000"); // placeholder (4 ký)
        
        String withoutCrc = sb.toString();
        String crc = calculateCrc16(withoutCrc.substring(0, withoutCrc.length() - 4));
        
        // Thay thế placeholder CRC (4 ký) bằng giá trị thật
        return withoutCrc.substring(0, withoutCrc.length() - 4) + crc;
    }
    
    private static String buildMerchantAccountField(String bankId, String accountNo) {
        // Chuẩn VietQR (giống img.vietqr.io): template A000000727,
        // 01 = BIN(6)+stk, 02 = "QRIBFTTA" (transaction type NAPAS).
        StringBuilder ma = new StringBuilder();
        appendTlv(ma, "00", "A000000727");
        appendTlv(ma, "01", VietQrBankBin.resolve(bankId) + accountNo);
        appendTlv(ma, "02", "QRIBFTTA");
        return ma.toString();
    }
    
    private static String buildAdditionalData(String content) {
        StringBuilder ad = new StringBuilder();
        // Sub-tag 08 = purpose of transaction / addInfo
        if (content != null && !content.isBlank()) {
            appendTlv(ad, "08", content);
        }
        return ad.toString();
    }

    private static void appendTlv(StringBuilder sb, String tag, String value) {
        sb.append(tag).append(String.format("%02d", value.length())).append(value);
    }
    
    /**
     * Tính CRC-16/CCITT-FALSE cho EMVCo payload.
     */
    private static String calculateCrc16(String data) {
        int crc = 0xFFFF;
        for (byte b : data.getBytes(java.nio.charset.StandardCharsets.UTF_8)) {
            crc ^= (b & 0xFF) << 8;
            for (int i = 0; i < 8; i++) {
                if ((crc & 0x8000) != 0) {
                    crc = (crc << 1) ^ 0x1021;
                } else {
                    crc <<= 1;
                }
                crc &= 0xFFFF;
            }
        }
        return String.format("%04X", crc);
    }
}
