package rentalhub_be.common.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** BIN phải khớp đúng ngân hàng — QR sai BIN là chuyển tiền sai nơi nhận. */
class VietQrBankBinTest {

    @Test
    void resolvesPopularBanksToOfficialBin() {
        assertEquals("970436", VietQrBankBin.resolve("VCB"));
        assertEquals("970422", VietQrBankBin.resolve("MB"));
        assertEquals("970416", VietQrBankBin.resolve("ACB"));
        assertEquals("970403", VietQrBankBin.resolve("STB"));
        assertEquals("970415", VietQrBankBin.resolve("ICB"));
        assertEquals("970405", VietQrBankBin.resolve("VBA"));
        assertEquals("970441", VietQrBankBin.resolve("VIB"));
    }

    @Test
    void resolvesAliasesAndLowercase() {
        assertEquals("970422", VietQrBankBin.resolve("mbbank"));
        assertEquals("970415", VietQrBankBin.resolve("VietinBank"));
        assertEquals("970449", VietQrBankBin.resolve("LPBank"));
    }

    @Test
    void acceptsSixDigitBinAsIs() {
        assertEquals("970436", VietQrBankBin.resolve("970436"));
    }

    @Test
    void unknownBankIsRejectedInsteadOfFallingBackToAnotherBank() {
        assertTrue(VietQrBankBin.find("KHONG_CO_NGAN_HANG").isEmpty());
        assertThrows(IllegalArgumentException.class,
                () -> VietQrBankBin.resolve("KHONG_CO_NGAN_HANG"));
        assertThrows(IllegalArgumentException.class, () -> VietQrBankBin.resolve(" "));
    }
}
