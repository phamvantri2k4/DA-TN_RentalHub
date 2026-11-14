package rentalhub_be.ai.rag;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import rentalhub_be.ai.model.SearchCriteria;
import rentalhub_be.ai.nlu.VietnameseTextNormalizer;
import rentalhub_be.entities.Hostel;
import rentalhub_be.entities.Post;

/**
 * Bước Reranking: chấm điểm cuối cùng cho mỗi ứng viên đã qua truy xuất lai dựa trên nhiều tín hiệu
 * (độ phù hợp nội dung, khoảng cách, giá, tiện ích, độ đầy đủ thông tin, độ mới) và điểm fusion RRF.
 *
 * <p>Điều kiện bắt buộc (giá/diện tích/tiện ích/khu vực/bán kính) đã được áp đặt ở tầng truy xuất
 * cấu trúc và tầng chặn kênh vector — reranker CHỈ sắp xếp trong tập ứng viên đã hợp lệ, điểm ngữ
 * nghĩa không bao giờ kéo một phòng vi phạm điều kiện bắt buộc vào kết quả.</p>
 */
public final class Reranker {

    // Trọng số chuẩn cho từng tín hiệu. Điểm cơ sở là trung bình có trọng số CHỈ trên các tín hiệu
    // thực sự có dữ liệu (bỏ khoảng cách khi thiếu toạ độ, bỏ tiện ích khi chưa xác minh, bỏ giá
    // khi người dùng không nêu giá) nên không sinh ra phần trăm phù hợp giả tạo.
    static final double W_SEMANTIC = 0.50;
    static final double W_DISTANCE = 0.25;
    static final double W_PRICE = 0.10;
    static final double W_AMENITY = 0.10;
    static final double W_COMPLETE = 0.03;
    static final double W_RECENCY = 0.02;

    /** Phần trọng số dành cho điểm fusion RRF khi có kênh vector hoạt động. */
    static final double FUSION_WEIGHT = 0.35;

    private Reranker() {
    }

    /** Bối cảnh cố định cho một lượt tìm kiếm (dùng lại cho mọi ứng viên). */
    public record RerankContext(
            SearchCriteria criteria,
            boolean locationRequested,
            boolean locationResolved,
            String locationDisplay,
            Map<Long, List<String>> amenityNamesByRoom,
            Map<String, String> amenityNamesByCode,
            boolean fusionAvailable,
            boolean amenityVerifiable) {
    }

    /** Kết quả chấm điểm một ứng viên. */
    public record RerankOutcome(
            double score,
            double semanticScore,
            double priceScore,
            double amenityScore,
            double completeness,
            double recency,
            double fusionScore,
            List<String> reasons) {
    }

    public static RerankOutcome rerank(RerankContext context, Post post, double semantic,
            Double distanceKm, double fusionNorm) {
        return rerank(context, post, semantic, distanceKm, fusionNorm, true);
    }

    public static RerankOutcome rerank(RerankContext context, Post post, double semantic,
            Double distanceKm, double fusionNorm, boolean semanticAvailable) {
        SearchCriteria criteria = context.criteria();
        Hostel hostel = post.getRoom().getHostel();

        boolean priceRequested = criteria.minPrice() != null || criteria.maxPrice() != null;
        boolean amenityRequested = !criteria.amenities().isEmpty() && context.amenityVerifiable();

        double priceScore = priceRequested ? priceFit(post.getRoom().getPrice(), criteria) : 0.0;
        double amenityScore = amenityRequested
                ? amenityFit(post.getRoom().getId(), criteria,
                        context.amenityNamesByRoom(), context.amenityNamesByCode())
                : 0.0;
        double completeness = completeness(post, hostel);
        double recency = recency(post.getCreatedAt());

        double weighted = semanticAvailable ? W_SEMANTIC * semantic : 0.0;
        double totalWeight = semanticAvailable ? W_SEMANTIC : 0.0;
        if (distanceKm != null) {
            weighted += W_DISTANCE * distanceFit(distanceKm, criteria.radiusKm());
            totalWeight += W_DISTANCE;
        }
        if (priceRequested) {
            weighted += W_PRICE * priceScore;
            totalWeight += W_PRICE;
        }
        if (amenityRequested) {
            weighted += W_AMENITY * amenityScore;
            totalWeight += W_AMENITY;
        }
        weighted += W_COMPLETE * completeness;
        totalWeight += W_COMPLETE;
        weighted += W_RECENCY * recency;
        totalWeight += W_RECENCY;
        double base = totalWeight > 0 ? weighted / totalWeight : 0.0;

        double fusion = context.fusionAvailable() ? clamp(fusionNorm) : 0.0;
        double score = context.fusionAvailable()
                ? (1.0 - FUSION_WEIGHT) * base + FUSION_WEIGHT * fusion
                : base;

        List<String> reasons = buildReasons(post, context, distanceKm,
                semanticAvailable ? semantic : 0.0, priceScore,
                amenityRequested, recency);
        return new RerankOutcome(clamp(score), semantic, priceScore, amenityScore, completeness, recency,
                fusion, reasons);
    }

    static double priceFit(BigDecimal price, SearchCriteria criteria) {
        if (price == null) {
            return 0.4;
        }
        double value = price.doubleValue();
        if (criteria.minPrice() != null && criteria.maxPrice() != null) {
            double low = criteria.minPrice().doubleValue();
            double high = criteria.maxPrice().doubleValue();
            if (value >= low && value <= high) {
                return 1.0;
            }
            double deviation = value < low
                    ? (low - value) / Math.max(low, 1.0)
                    : (value - high) / Math.max(high, 1.0);
            return clamp(1.0 - deviation);
        }
        if (criteria.maxPrice() != null) {
            double high = criteria.maxPrice().doubleValue();
            return value <= high ? 1.0 : clamp(high / Math.max(value, 1.0));
        }
        if (criteria.minPrice() != null) {
            double low = criteria.minPrice().doubleValue();
            return value >= low ? 1.0 : clamp(value / Math.max(low, 1.0));
        }
        return 0.5;
    }

    static double amenityFit(Long roomId, SearchCriteria criteria,
            Map<Long, List<String>> amenityNamesByRoom, Map<String, String> amenityNamesByCode) {
        List<String> requested = criteria.amenities();
        if (requested.isEmpty()) {
            return 0.5;
        }
        List<String> present = amenityNamesByRoom.getOrDefault(roomId, List.of());
        if (present.isEmpty()) {
            return 0.0;
        }
        long matched = requested.stream()
                .filter(code -> containsAmenity(present, code, amenityNamesByCode.get(code)))
                .count();
        return clamp((double) matched / requested.size());
    }

    /**
     * So khớp mã tiện ích với danh sách tiện ích hiện có của phòng. Phòng lưu TÊN hiển thị
     * ("Máy lạnh") trong khi tiêu chí là MÃ ("AIR_CONDITIONER"), nên khớp theo tên hiển thị tra từ
     * danh mục trước, rồi mới thử khớp trực tiếp mã (đã bỏ dấu).
     */
    static boolean containsAmenity(List<String> presentNames, String code, String displayName) {
        String normalizedCode = VietnameseTextNormalizer.normalize(code.replace('_', ' '));
        String normalizedName = displayName == null ? null : VietnameseTextNormalizer.normalize(displayName);
        for (String name : presentNames) {
            String normalizedPresent = VietnameseTextNormalizer.normalize(name);
            if (normalizedName != null && normalizedPresent.equals(normalizedName)) {
                return true;
            }
            if (normalizedPresent.equals(normalizedCode)) {
                return true;
            }
        }
        return false;
    }

    static double completeness(Post post, Hostel hostel) {
        int total = 6;
        int present = 0;
        if (post.getDescription() != null && !post.getDescription().isBlank()) {
            present++;
        }
        if (post.getRoom().getDescription() != null && !post.getRoom().getDescription().isBlank()) {
            present++;
        }
        if (post.getRoom().getArea() != null) {
            present++;
        }
        if (hostel != null && hostel.getAddress() != null && !hostel.getAddress().isBlank()) {
            present++;
        }
        if (hostel != null && hostel.getLatitude() != null && hostel.getLongitude() != null) {
            present++;
        }
        if (post.getRoom().getPrice() != null) {
            present++;
        }
        return (double) present / total;
    }

    static double recency(LocalDateTime createdAt) {
        if (createdAt == null) {
            return 0.5;
        }
        long days = ChronoUnit.DAYS.between(createdAt, LocalDateTime.now());
        return clamp(1.0 - Math.max(0, days) / 30.0);
    }

    static double distanceFit(Double distanceKm, Double radiusKm) {
        if (distanceKm == null) {
            return 0.0;
        }
        if (radiusKm != null && radiusKm > 0) {
            return clamp(1.0 - distanceKm / radiusKm);
        }
        return clamp(1.0 / (1.0 + distanceKm / 2.0));
    }

    public static double normalizeSemantic(double cosine) {
        return clamp((cosine + 1.0) / 2.0);
    }

    static double clamp(double value) {
        if (value < 0) {
            return 0.0;
        }
        return Math.min(value, 1.0);
    }

    private static List<String> buildReasons(Post post, RerankContext context, Double distanceKm,
            double semantic, double priceScore, boolean amenityRequested, double recency) {
        SearchCriteria criteria = context.criteria();
        List<String> reasons = new ArrayList<>();
        if (semantic >= 0.55) {
            reasons.add("Khớp nội dung tìm kiếm");
        }
        if (distanceKm != null) {
            String distance = formatKm(distanceKm);
            if (criteria.radiusKm() != null && distanceKm > criteria.radiusKm()) {
                reasons.add("Ngoài bán kính " + formatKm(criteria.radiusKm()) + " (cách " + distance + ")");
            } else if (criteria.radiusKm() != null) {
                reasons.add("Trong bán kính " + formatKm(criteria.radiusKm()) + " (cách " + distance + ")");
            } else {
                reasons.add("Cách " + safe(context.locationDisplay()) + " khoảng " + distance);
            }
        } else if (context.locationRequested()) {
            // Người dùng có nêu địa điểm nhưng không tính được khoảng cách → nói thẳng, không bịa.
            reasons.add("Khu vực \"" + safe(context.locationDisplay()) + "\" — chưa xác minh được khoảng cách");
        }
        BigDecimal price = post.getRoom().getPrice();
        boolean priceRequested = criteria.minPrice() != null || criteria.maxPrice() != null;
        if (priceRequested && price != null && priceScore >= 0.999) {
            reasons.add("Đúng khoảng giá");
        } else if (priceRequested && price != null && criteria.maxPrice() != null
                && price.compareTo(criteria.maxPrice()) > 0) {
            reasons.add("Vượt ngân sách " + money(price.subtract(criteria.maxPrice())));
        } else if (priceRequested && price != null && criteria.minPrice() != null
                && price.compareTo(criteria.minPrice()) < 0) {
            reasons.add("Thấp hơn khoảng giá " + money(criteria.minPrice().subtract(price)));
        }
        // Chỉ cộng/giải thích tiện ích khi dữ liệu tiện ích thực sự xác minh được.
        if (amenityRequested) {
            boolean allMatched = amenityFit(post.getRoom().getId(), criteria,
                    context.amenityNamesByRoom(), context.amenityNamesByCode()) >= 0.999;
            if (allMatched) {
                List<String> names = criteria.amenities().stream()
                        .map(code -> context.amenityNamesByCode().getOrDefault(code, code))
                        .toList();
                reasons.add("Đủ tiện ích: " + String.join(", ", names));
            }
        }
        if (recency >= 0.9) {
            reasons.add("Mới đăng gần đây");
        }
        return reasons;
    }

    private static String money(BigDecimal amount) {
        return String.format("%,d", amount.longValue()).replace(',', '.') + "đ";
    }

    private static String formatKm(double value) {
        double rounded = BigDecimal.valueOf(value).setScale(1, java.math.RoundingMode.HALF_UP).doubleValue();
        return trimNumber(rounded) + " km";
    }

    private static String trimNumber(double value) {
        if (value == Math.floor(value)) {
            return String.valueOf((long) value);
        }
        return String.valueOf(value);
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }
}
