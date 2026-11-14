# Spec review - FEAT-ai-search-location-matching - attempt 2

Verdict: CHANGES_REQUESTED
Checks performed:
- Read `GEMINI.md`, the complete revised `spec.md`, and `reviews/spec-review-1.md`.
- Verified the prior retrieval/window findings against `AiRoomSearchService.fetch()` / `findCandidates()` and `PostSearchSpecifications`.
- Verified location extraction and geocoder contracts in `RuleBasedCriteriaExtractor`, `CriteriaGuard`, `GeocodingService`, `GeoPoint`, and `SearchCriteria`.
- Verified the migration's `utf8mb4_0900_ai_ci` collation and the datasource's `DB_URL` configuration; checked existing AI search and extractor tests.
Findings:
- [major] spec.md:32 - The classifier must identify “any explicit conflicting city/province” in province/ward/address and handle fields containing multiple cities, but the spec defines no complete source or recognition rule for city/province names. The existing supported aliases are only a small hard-coded set, and `GeoPoint` supplies no jurisdiction catalog. Implementations therefore cannot consistently decide which arbitrary address phrases are explicit jurisdictions versus street/place text, so CONFLICT outcomes and the associated hard veto are not fully determinate. Define the evidence source/closed recognition rules (including unsupported or unknown place names) and test them. - fix: Specify how the classifier recognizes all explicit jurisdiction phrases it is required to conflict-check, or bound the rule to an explicit supported set and state the fallback outcome.
- [major] spec.md:31, spec.md:34 - POI extraction and the “comparable administrative locality” needed for address rescue are not operationally defined. The current extracted search contract is a `locationText` plus optional radius; `GeoPoint` contains coordinates, display name, source, and bbox, but no POI kind or administrative locality. The spec does not say how to classify a phrase as a POI or derive its comparable jurisdiction (for example, whether “Đại học Quy Nhơn” compares as “Quy Nhơn”, and from which source). Different implementations can consequently rescue different address-only candidates or apply different conflict vetoes. - fix: Define deterministic POI-kind and administrative-locality derivation using available extraction/geocoder data, including the rule when that locality cannot be established, and add concrete extraction/classification cases.
Open questions for the human:
- None; both gaps can be resolved by specifying deterministic recognition and derivation rules.
