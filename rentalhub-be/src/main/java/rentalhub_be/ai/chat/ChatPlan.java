package rentalhub_be.ai.chat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import rentalhub_be.ai.model.SearchCriteria;

/**
 * Kế hoạch cho một lượt chat do LLM lập ra, đã qua {@link CriteriaGuard} kiểm chứng.
 *
 * <p>{@code directReply} chỉ dùng cho các intent không cần tìm kiếm (chào hỏi, hỏi chung,
 * ngoài phạm vi). Với SEARCH_ROOM / MODIFY_SEARCH, hệ thống mới là bên tìm và trả lời.</p>
 */
public record ChatPlan(
        ChatIntent intent,
        boolean inScope,
        String rewrittenQuery,
        String location,
        String keyword,
        BigDecimal minPrice,
        BigDecimal maxPrice,
        BigDecimal minArea,
        BigDecimal maxArea,
        List<String> amenities,
        Double radiusKm,
        String sort,
        String directReply) {

    public boolean shouldSearch() {
        return inScope && (intent == ChatIntent.SEARCH_ROOM || intent == ChatIntent.MODIFY_SEARCH);
    }

    /** Chuyển tiêu chí đã kiểm chứng sang model tìm kiếm nội bộ. */
    public SearchCriteria toCriteria() {
        SearchCriteria criteria = new SearchCriteria();
        if (keyword != null && !keyword.isBlank()) {
            criteria.keyword(keyword.trim());
        }
        criteria.minPrice(minPrice);
        criteria.maxPrice(maxPrice);
        criteria.minArea(minArea);
        criteria.maxArea(maxArea);
        if (amenities != null) {
            amenities.stream().filter(Objects::nonNull).forEach(criteria::addAmenity);
        }
        if (location != null && !location.isBlank()) {
            criteria.locationText(location.trim());
            criteria.locationRequested(true);
        }
        criteria.radiusKm(radiusKm);
        criteria.sort(sort);
        return criteria;
    }
}
