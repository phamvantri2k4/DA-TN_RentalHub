package rentalhub_be.ai.dto;

/** Tuỳ chọn cho giao diện AI Search: tiện ích có thật, cách sắp xếp và câu mẫu. */
public record AiSearchOptionsResponse(
        java.util.List<AmenityOption> amenities,
        java.util.List<String> sortOptions,
        java.util.List<String> exampleQueries) {

    public record AmenityOption(String code, String name, String category) {
    }
}
