package rentalhub_be.ai.search;

import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import org.springframework.data.jpa.domain.Specification;
import rentalhub_be.common.constant.HostelStatus;
import rentalhub_be.common.constant.PostStatus;
import rentalhub_be.common.constant.RoomStatus;
import rentalhub_be.common.util.PageRequestUtils;
import rentalhub_be.entities.Post;
import rentalhub_be.entities.Hostel;

/**
 * Tiêu chí lọc cứng (must-have) cho AI Search — tái sử dụng đúng quy tắc phạm vi công khai của
 * hệ thống: tin đăng {@code PUBLISHED}, phòng {@code AVAILABLE}, nhà trọ {@code ACTIVE}.
 *
 * <p>Mọi bộ lọc giá/diện tích/tiện ích/vị trí đều là điều kiện bắt buộc ở lượt chặt (strict).
 * Từ khoá KHÔNG nằm trong đây vì nó chỉ là tín hiệu xếp hạng mềm.</p>
 */
public final class PostSearchSpecifications {

    private PostSearchSpecifications() {
    }

    /** Phạm vi công khai dùng chung — nguồn sự thật là bảng Posts/Rooms/Hostels. */
    public static Specification<Post> publicScope() {
        return (root, query, builder) -> builder.and(
                builder.equal(root.get("status"), PostStatus.PUBLISHED),
                builder.equal(root.get("room").get("status"), RoomStatus.AVAILABLE),
                builder.equal(root.get("room").get("hostel").get("status"), HostelStatus.ACTIVE));
    }

    /** Lọc theo khoảng giá (VND) của phòng. */
    public static Specification<Post> priceRange(BigDecimal min, BigDecimal max) {
        return (root, query, builder) -> {
            Expression<BigDecimal> price = root.get("room").get("price").as(BigDecimal.class);
            if (min != null && max != null) {
                return builder.between(price, min, max);
            }
            if (min != null) {
                return builder.greaterThanOrEqualTo(price, min);
            }
            if (max != null) {
                return builder.lessThanOrEqualTo(price, max);
            }
            return builder.conjunction();
        };
    }

    /** Lọc theo khoảng diện tích (m2). Phòng không khai diện tích sẽ bị loại khi có lọc. */
    public static Specification<Post> areaRange(BigDecimal min, BigDecimal max) {
        return (root, query, builder) -> {
            Expression<BigDecimal> area = root.get("room").get("area").as(BigDecimal.class);
            if (min != null && max != null) {
                return builder.between(area, min, max);
            }
            if (min != null) {
                return builder.greaterThanOrEqualTo(area, min);
            }
            if (max != null) {
                return builder.lessThanOrEqualTo(area, max);
            }
            return builder.conjunction();
        };
    }

    /** Hộp bao địa lý quanh tâm (đã xác minh toạ độ) — bước lọc thô trước Haversine. */
    public static Specification<Post> withinBoundingBox(
            double minLatitude, double maxLatitude, double minLongitude, double maxLongitude) {
        return (root, query, builder) -> {
            Expression<BigDecimal> latitude =
                    root.get("room").get("hostel").get("latitude").as(BigDecimal.class);
            Expression<BigDecimal> longitude =
                    root.get("room").get("hostel").get("longitude").as(BigDecimal.class);
            return builder.and(
                    builder.isNotNull(latitude),
                    builder.isNotNull(longitude),
                    builder.between(latitude, BigDecimal.valueOf(minLatitude), BigDecimal.valueOf(maxLatitude)),
                    builder.between(longitude, BigDecimal.valueOf(minLongitude), BigDecimal.valueOf(maxLongitude)));
        };
    }

    /** Chỉ giữ phòng nằm trong danh sách mã phòng (dùng cho lọc tiện ích). */
    public static Specification<Post> roomIdIn(Collection<Long> roomIds) {
        return (root, query, builder) -> {
            if (roomIds == null || roomIds.isEmpty()) {
                // Tiện ích yêu cầu nhưng không phòng nào có → không khớp (đúng nghĩa lọc bắt buộc).
                return builder.disjunction();
            }
            return root.get("room").get("id").in(roomIds);
        };
    }

    /**
     * Khớp mềm theo mô tả địa chỉ khi KHÔNG xác minh được toạ độ. Dùng cho trường hợp người dùng
     * nêu địa điểm nhưng geocoder không giải được — kết quả chỉ dựa trên tên/địa chỉ gần đúng và
     * được công bố rõ là không chính xác về khoảng cách.
     */
    public static Specification<Post> locationTextMatches(Collection<String> tokens) {
        return locationTextMatches(tokens, false);
    }

    /**
     * Location fallback matching: every meaningful location token must appear somewhere in the
     * combined address, while token order and field boundaries are irrelevant.
     */
    public static Specification<Post> locationTextMatches(Collection<String> tokens, boolean requireAll) {
        return (root, query, builder) -> {
            if (tokens == null || tokens.isEmpty()) {
                return builder.disjunction();
            }
            Expression<String> address = root.get("room").get("hostel").get("address").as(String.class);
            Expression<String> ward = root.get("room").get("hostel").get("ward").as(String.class);
            Expression<String> province = root.get("room").get("hostel").get("province").as(String.class);
            List<Predicate> tokenPredicates = new ArrayList<>();
            for (String token : tokens) {
                if (token == null || token.isBlank()) {
                    continue;
                }
                String pattern = "%" + PageRequestUtils.escapeLikePattern(token.toLowerCase(Locale.ROOT)) + "%";
                tokenPredicates.add(builder.or(
                        builder.like(builder.lower(address), pattern, '!'),
                        builder.like(builder.lower(ward), pattern, '!'),
                        builder.like(builder.lower(province), pattern, '!')));
            }
            if (tokenPredicates.isEmpty()) {
                return builder.disjunction();
            }
            return requireAll
                    ? builder.and(tokenPredicates.toArray(new Predicate[0]))
                    : builder.or(tokenPredicates.toArray(new Predicate[0]));
        };
    }

    /** Any verified city alias may match, while all meaningful tokens inside each phrase are required. */
    public static Specification<Post> locationTextMatchesAnyPhrase(Collection<String> phrases) {
        return (root, query, builder) -> {
            if (phrases == null || phrases.isEmpty()) return builder.disjunction();
            Expression<String> address = root.get("room").get("hostel").get("address").as(String.class);
            Expression<String> ward = root.get("room").get("hostel").get("ward").as(String.class);
            Expression<String> province = root.get("room").get("hostel").get("province").as(String.class);
            List<Predicate> phrasePredicates = new ArrayList<>();
            for (String phrase : phrases) {
                List<Predicate> tokens = new ArrayList<>();
                for (String token : phrase.split("\\s+")) {
                    if (token.isBlank()) continue;
                    String pattern = "%" + PageRequestUtils.escapeLikePattern(token.toLowerCase(Locale.ROOT)) + "%";
                    tokens.add(builder.or(builder.like(builder.lower(address), pattern, '!'),
                            builder.like(builder.lower(ward), pattern, '!'),
                            builder.like(builder.lower(province), pattern, '!')));
                }
                if (!tokens.isEmpty()) phrasePredicates.add(builder.and(tokens.toArray(new Predicate[0])));
            }
            return phrasePredicates.isEmpty() ? builder.disjunction()
                    : builder.or(phrasePredicates.toArray(new Predicate[0]));
        };
    }

    /** Final in-memory safety check for city searches, using address fields only (never title/name). */
    public static boolean addressMatchesAnyPhrase(Post post, Collection<String> phrases) {
        if (post == null || post.getRoom() == null || post.getRoom().getHostel() == null
                || phrases == null || phrases.isEmpty()) return false;
        Hostel hostel = post.getRoom().getHostel();
        String address = rentalhub_be.ai.nlu.VietnameseTextNormalizer.normalize(
                String.join(" ", java.util.Arrays.asList(
                        hostel.getAddress(), hostel.getWard(), hostel.getProvince()).stream()
                        .filter(java.util.Objects::nonNull).toList()));
        for (String phrase : phrases) {
            String normalizedPhrase = rentalhub_be.ai.nlu.VietnameseTextNormalizer.normalize(phrase);
            if (!normalizedPhrase.isBlank() && address.contains(normalizedPhrase)) return true;
            String[] tokens = normalizedPhrase.split("\\s+");
            boolean allTokensMatch = tokens.length > 1;
            for (String token : tokens) {
                boolean tokenMatches = java.util.regex.Pattern.compile(
                        "(?<![a-z0-9])" + java.util.regex.Pattern.quote(token) + "(?![a-z0-9])")
                        .matcher(address).find();
                allTokensMatch &= tokenMatches;
            }
            // Whole multi-word phrase (all tokens) or an exact single-token alias such as HCM.
            if (allTokensMatch || (tokens.length == 1 && java.util.regex.Pattern.compile(
                    "(?<![a-z0-9])" + java.util.regex.Pattern.quote(tokens[0]) + "(?![a-z0-9])")
                    .matcher(address).find())) return true;
        }
        return false;
    }
}
