package rentalhub_be.ai.dto;

import java.math.BigDecimal;
import java.util.List;

/** Tiêu chí có cấu trúc đã trích xuất — hiển thị dạng chip để người dùng chỉnh lại. */
public record AiSearchCriteriaDto(
        String keyword,
        BigDecimal minPrice,
        BigDecimal maxPrice,
        BigDecimal minArea,
        BigDecimal maxArea,
        List<String> amenities,
        String location,
        Double radiusKm,
        String sort,
        boolean locationResolved) {
}
