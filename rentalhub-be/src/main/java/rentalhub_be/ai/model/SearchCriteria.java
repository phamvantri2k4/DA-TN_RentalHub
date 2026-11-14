package rentalhub_be.ai.model;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Tiêu chí tìm kiếm đã trích xuất từ câu ngôn ngữ tự nhiên. Chỉ chứa những gì người dùng
 * thực sự nêu — hệ thống KHÔNG tự suy diễn thêm tiêu chí.
 */
public final class SearchCriteria {

    private String keyword;
    private BigDecimal minPrice;
    private BigDecimal maxPrice;
    private BigDecimal minArea;
    private BigDecimal maxArea;
    private final Set<String> amenities = new LinkedHashSet<>();
    private String locationText;
    private Double latitude;
    private Double longitude;
    private Double radiusKm;
    /** Hộp bao địa danh [west, south, east, north] (tuỳ chọn, chỉ khi đã xác minh). */
    private double[] locationBbox;
    private String sort;
    private boolean locationRequested;

    public SearchCriteria() {
    }

    public static SearchCriteria copyOf(SearchCriteria source) {
        SearchCriteria copy = new SearchCriteria();
        if (source == null) {
            return copy;
        }
        copy.keyword = source.keyword;
        copy.minPrice = source.minPrice;
        copy.maxPrice = source.maxPrice;
        copy.minArea = source.minArea;
        copy.maxArea = source.maxArea;
        copy.amenities.addAll(source.amenities);
        copy.locationText = source.locationText;
        copy.latitude = source.latitude;
        copy.longitude = source.longitude;
        copy.radiusKm = source.radiusKm;
        copy.locationBbox = source.locationBbox == null ? null : source.locationBbox.clone();
        copy.sort = source.sort;
        copy.locationRequested = source.locationRequested;
        return copy;
    }

    public String keyword() {
        return keyword;
    }

    public void keyword(String keyword) {
        this.keyword = keyword;
    }

    public BigDecimal minPrice() {
        return minPrice;
    }

    public void minPrice(BigDecimal minPrice) {
        this.minPrice = minPrice;
    }

    public BigDecimal maxPrice() {
        return maxPrice;
    }

    public void maxPrice(BigDecimal maxPrice) {
        this.maxPrice = maxPrice;
    }

    public BigDecimal minArea() {
        return minArea;
    }

    public void minArea(BigDecimal minArea) {
        this.minArea = minArea;
    }

    public BigDecimal maxArea() {
        return maxArea;
    }

    public void maxArea(BigDecimal maxArea) {
        this.maxArea = maxArea;
    }

    public List<String> amenities() {
        return new ArrayList<>(amenities);
    }

    public Set<String> amenitySet() {
        return amenities;
    }

    public void addAmenity(String code) {
        amenities.add(code);
    }

    public void removeAmenity(String code) {
        amenities.remove(code);
    }

    public String locationText() {
        return locationText;
    }

    public void locationText(String locationText) {
        this.locationText = locationText;
    }

    public Double latitude() {
        return latitude;
    }

    public Double longitude() {
        return longitude;
    }

    public void coordinates(Double latitude, Double longitude) {
        this.latitude = latitude;
        this.longitude = longitude;
    }

    public double[] locationBbox() {
        return locationBbox == null ? null : locationBbox.clone();
    }

    public void locationBbox(double[] bbox) {
        this.locationBbox = bbox == null ? null : bbox.clone();
    }

    public Double radiusKm() {
        return radiusKm;
    }

    public void radiusKm(Double radiusKm) {
        this.radiusKm = radiusKm;
    }

    public String sort() {
        return sort;
    }

    public void sort(String sort) {
        this.sort = sort;
    }

    public boolean locationRequested() {
        return locationRequested;
    }

    public void locationRequested(boolean locationRequested) {
        this.locationRequested = locationRequested;
    }

    public boolean hasCoordinates() {
        return latitude != null && longitude != null;
    }

    /** Có ít nhất một tiêu chí lọc/định vị/từ khoá hay không. */
    public boolean hasAnyFilter() {
        return (keyword != null && !keyword.isBlank())
                || minPrice != null || maxPrice != null
                || minArea != null || maxArea != null
                || !amenities.isEmpty()
                || hasCoordinates();
    }

    /**
     * Trả về true khi tất cả các trường đều null/rỗng — dùng để phát hiện
     * trường hợp LLM không khả dụng và trả về baseline rỗng.
     */
    public boolean isEmpty() {
        return keyword == null && minPrice == null && maxPrice == null
                && minArea == null && maxArea == null && amenities.isEmpty()
                && locationText == null && latitude == null && longitude == null
                && radiusKm == null && sort == null;
    }
}
