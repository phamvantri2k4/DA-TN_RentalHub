package rentalhub_be.ai.nlu;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import rentalhub_be.ai.nlu.VietnamesePriceParser.PriceClause;

/**
 * Kiểm thử bộ phân tích số tiền tiếng Việt — đặc biệt các cụm có "phần lẻ" ("1 triệu 9") và
 * "rưỡi" từng bị cắt sai trước đây.
 */
class VietnamesePriceParserTest {

    private Optional<PriceClause> parse(String query) {
        String normalized = VietnamesePriceParser.normalizeGroupedAmounts(
                VietnameseTextNormalizer.normalizeForExtraction(query));
        return VietnamesePriceParser.parse(normalized);
    }

    private void assertMax(String query, long expected) {
        PriceClause clause = parse(query).orElseThrow();
        assertNull(clause.min(), query);
        assertEquals(0, clause.max().compareTo(BigDecimal.valueOf(expected)), query);
    }

    private void assertMin(String query, long expected) {
        PriceClause clause = parse(query).orElseThrow();
        assertEquals(0, clause.min().compareTo(BigDecimal.valueOf(expected)), query);
        assertNull(clause.max(), query);
    }

    @Test
    void underOneMillion() {
        assertMax("Dưới 1 triệu", 1_000_000);
    }

    @Test
    void underOneMillionFiveSubAmount() {
        assertMax("Dưới 1 triệu 5", 1_500_000);
    }

    @Test
    void underOneMillionNineSubAmountIsNotTruncated() {
        assertMax("Dưới 1 triệu 9", 1_900_000);
        assertMax("dưới 1 triệu 9", 1_900_000);
        assertMax("duoi 1 trieu 9", 1_900_000);
    }

    @Test
    void underTwoMillion() {
        assertMax("Dưới 2 triệu", 2_000_000);
    }

    @Test
    void underTwoMillionFiveSubAmount() {
        assertMax("Dưới 2 triệu 5", 2_500_000);
    }

    @Test
    void approxThreeMillion() {
        assertMax("Khoảng 3 triệu", 3_000_000);
    }

    @Test
    void tamTwoMillionRuoi() {
        assertMax("Tầm 2 triệu rưỡi", 2_500_000);
    }

    @Test
    void fromTwoToThreeMillion() {
        PriceClause clause = parse("Từ 2 triệu đến 3 triệu").orElseThrow();
        assertEquals(0, clause.min().compareTo(BigDecimal.valueOf(2_000_000)));
        assertEquals(0, clause.max().compareTo(BigDecimal.valueOf(3_000_000)));
        assertEquals(VietnamesePriceParser.Kind.RANGE, clause.kind());
    }

    @Test
    void khongQuaTwoMillion() {
        assertMax("Không quá 2 triệu", 2_000_000);
    }

    @Test
    void toiDaOneMillionEight() {
        assertMax("Tối đa 1 triệu 8", 1_800_000);
    }

    @Test
    void decimalMillions() {
        assertMax("1,9 triệu", 1_900_000);
        assertMax("1.5 triệu", 1_500_000);
    }

    @Test
    void shorthandTrSubAmount() {
        assertMax("3tr5", 3_500_000);
        assertMax("2tr", 2_000_000);
    }

    @Test
    void thousandAndHundredThousandUnits() {
        assertMax("500 nghìn", 500_000);
        assertMax("5 trăm nghìn", 500_000);
    }

    @Test
    void minComparators() {
        assertMin("trên 2 triệu", 2_000_000);
        assertMin("hơn 3 triệu", 3_000_000);
        assertMin("ít nhất 2,5 triệu", 2_500_000);
    }

    @Test
    void cheapComparativeWithoutExplicitAmountIsNotAZeroOrInventedBudget() {
        assertTrue(parse("giá rẻ hơn").isEmpty());
    }

    @Test
    void groupedThousandsAreNormalised() {
        assertMax("dưới 3.000.000", 3_000_000);
        assertMax("dưới 1,500,000", 1_500_000);
    }

    @Test
    void smallUnitlessNumbersAreNotTreatedAsMoney() {
        assertTrue(parse("phòng 25m2").isEmpty());
        assertTrue(parse("phòng 3-4 người").isEmpty());
    }
}
