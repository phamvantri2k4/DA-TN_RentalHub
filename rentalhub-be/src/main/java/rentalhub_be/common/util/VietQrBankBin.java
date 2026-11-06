package rentalhub_be.common.util;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Ánh xạ mã ngân hàng VietQR (VCB, TCB, MB...) sang BIN 6 số theo danh sách
 * chính thức của api.vietqr.io/v2/banks. Không fallback sang ngân hàng khác:
 * mã lạ phải báo lỗi để QR không chuyển tiền sai ngân hàng.
 */
public final class VietQrBankBin {

    private static final Map<String, String> BIN_BY_CODE = Map.ofEntries(
            // Mã ngân hàng VietQR (api.vietqr.io/v2/banks).
            Map.entry("ICB", "970415"),
            Map.entry("VCB", "970436"),
            Map.entry("BIDV", "970418"),
            Map.entry("VBA", "970405"),
            Map.entry("OCB", "970448"),
            Map.entry("MB", "970422"),
            Map.entry("TCB", "970407"),
            Map.entry("ACB", "970416"),
            Map.entry("VPB", "970432"),
            Map.entry("TPB", "970423"),
            Map.entry("STB", "970403"),
            Map.entry("HDB", "970437"),
            Map.entry("VCCB", "970454"),
            Map.entry("SCB", "970429"),
            Map.entry("VIB", "970441"),
            Map.entry("SHB", "970443"),
            Map.entry("EIB", "970431"),
            Map.entry("MSB", "970426"),
            Map.entry("SGICB", "970400"),
            Map.entry("BAB", "970409"),
            Map.entry("PVCB", "970412"),
            Map.entry("NCB", "970419"),
            Map.entry("SHBVN", "970424"),
            Map.entry("ABB", "970425"),
            Map.entry("VAB", "970427"),
            Map.entry("NAB", "970428"),
            Map.entry("PGB", "970430"),
            Map.entry("VIETBANK", "970433"),
            Map.entry("BVB", "970438"),
            Map.entry("SEAB", "970440"),
            Map.entry("COOPBANK", "970446"),
            Map.entry("LPB", "970449"),
            Map.entry("KLB", "970452"),
            Map.entry("CBB", "970444"),
            Map.entry("MBV", "970414"),
            Map.entry("IVB", "970434"),
            Map.entry("CIMB", "422589"),
            Map.entry("WVN", "970457"),
            Map.entry("KBANK", "668888"),
            Map.entry("CAKE", "546034"),
            Map.entry("UBANK", "546035"),
            Map.entry("TIMO", "963388"),
            // Alias tên ngân hàng/tên viết tắt cũ để dữ liệu đã lưu vẫn dùng được.
            Map.entry("VIETCOMBANK", "970436"),
            Map.entry("TECHCOMBANK", "970407"),
            Map.entry("MBBANK", "970422"),
            Map.entry("VPBANK", "970432"),
            Map.entry("TPBANK", "970423"),
            Map.entry("SACOMBANK", "970403"),
            Map.entry("HDBANK", "970437"),
            Map.entry("VIETINBANK", "970415"),
            Map.entry("CTG", "970415"),
            Map.entry("AGRIBANK", "970405"),
            Map.entry("AGB", "970405"),
            Map.entry("LPBANK", "970449"),
            Map.entry("LVPB", "970449"),
            Map.entry("LIENVIETPOSTBANK", "970449"),
            Map.entry("PVCOMBANK", "970412"),
            Map.entry("SAIGONBANK", "970400"),
            Map.entry("KIENLONGBANK", "970452"),
            Map.entry("NAMABANK", "970428"),
            Map.entry("BAOVIETBANK", "970438"),
            Map.entry("SEABANK", "970440"),
            Map.entry("EXIMBANK", "970431"),
            Map.entry("ABBANK", "970425"),
            Map.entry("VIETABANK", "970427"),
            Map.entry("PGBANK", "970430"),
            Map.entry("SHINHANBANK", "970424"),
            Map.entry("VIETCAPITALBANK", "970454"),
            Map.entry("WOORI", "970457"),
            Map.entry("NVB", "970419"));

    private VietQrBankBin() {
    }

    /**
     * BIN của mã ngân hàng; empty khi mã không nằm trong danh sách hỗ trợ.
     * Chấp nhận cả BIN 6 số đã lưu sẵn.
     */
    public static Optional<String> find(String bankId) {
        if (bankId == null || bankId.isBlank()) {
            return Optional.empty();
        }
        String code = bankId.trim().toUpperCase(Locale.ROOT);
        if (code.matches("\\d{6}")) {
            return Optional.of(code);
        }
        return Optional.ofNullable(BIN_BY_CODE.get(code));
    }

    /** BIN bắt buộc phải xác định được — dùng khi sinh QR. */
    public static String resolve(String bankId) {
        return find(bankId).orElseThrow(() -> new IllegalArgumentException(
                "Mã ngân hàng không được VietQR hỗ trợ: " + bankId));
    }
}
