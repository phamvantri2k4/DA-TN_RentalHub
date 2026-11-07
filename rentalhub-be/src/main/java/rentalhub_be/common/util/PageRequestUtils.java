package rentalhub_be.common.util;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/** Shared normalization for paged list endpoints. */
public final class PageRequestUtils {

    public static final int MAX_PAGE_SIZE = 50;
    private static final Sort DEFAULT_SORT = Sort.by(Sort.Direction.DESC, "createdAt")
            .and(Sort.by(Sort.Direction.DESC, "id"));

    private PageRequestUtils() {
    }

    public static Pageable sanitize(Pageable pageable, int defaultSize) {
        return sanitize(pageable, defaultSize, DEFAULT_SORT);
    }

    public static Pageable sanitize(Pageable pageable, int defaultSize, Sort defaultSort) {
        int safePage = Math.max(pageable.getPageNumber(), 0);
        int safeSize = pageable.getPageSize() < 1 ? defaultSize
                : Math.min(pageable.getPageSize(), MAX_PAGE_SIZE);
        return PageRequest.of(safePage, safeSize, defaultSort);
    }

    public static String normalizeKeyword(String keyword) {
        return keyword == null ? "" : keyword.trim();
    }

    /** Escape LIKE wildcards so user keywords are matched literally (query uses ESCAPE '!'). */
    public static String escapeLikePattern(String keyword) {
        return keyword
                .replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_");
    }

    /** Sort giảm dần theo một trường, kèm id giảm dần để thứ tự ổn định giữa các trang. */
    public static Sort desc(String field) {
        return Sort.by(Sort.Direction.DESC, field).and(Sort.by(Sort.Direction.DESC, "id"));
    }
}
