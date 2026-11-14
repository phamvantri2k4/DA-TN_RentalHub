# FEAT-ai-search-location-matching - Reliable AI room-search location matching

## 1. Problem and goal

AI room search can omit rooms whose address identifies the requested city when coordinates are absent or stale, or include rooms whose address identifies a different city because coordinates fall inside a broad geocoder bbox. Make location eligibility a deterministic hard filter before ranking, RAG context, and response composition, without changing public contracts or schema.

## 2. Users and use cases

- A renter searches for a city, province, district, ward, or named place and expects results consistent with that place.
- A city search should include a locally identified listing despite missing/out-of-bbox coordinates, and exclude a listing explicitly identified with another city despite in-bbox coordinates.
- A named point of interest (POI) search may use coordinates to identify the place, but must not imply radius/distance eligibility unless a radius was requested.

## 3. Scope

### 3.1 In scope

- Location extraction, normalization, candidate retrieval, and hard eligibility in backend AI room search.
- Explicit locality-vs-coordinate precedence for city/admin area searches; strict coordinate radius checks.
- Accurate, explicitly bounded candidate-window pagination semantics.
- Location-specific tests, while preserving response shape and database schema.

### 3.2 Out of scope

- Correcting listing data, bulk geocoding, new verification fields/index columns, or schema migrations.
- Changes to regular room-list search, maps, hostel CRUD, geocoder provider, or unrelated AI ranking.
- New endpoint, request/response fields, UI changes, or address-derived distance claims.
- Guaranteeing exhaustive search beyond the existing configured candidate cap.

## 4. Functional requirements

- **FR-1 — Extract one deterministic constraint:** Resolve a concrete requested location to one normalized location phrase and, when the existing extractor/canonicalizer can establish it, classify it as an administrative-area or radius constraint. Do not infer a POI kind from wording alone: a non-administrative phrase with successful geocoding is treated under FR-4; without geocoding it is unresolved and follows FR-4's conservative miss rule. Generic area words alone are not locations. If extraction yields competing locations, choose the highest-precedence explicit location phrase in user text; ties use earliest character position, then the longest phrase at that position. Do not merge constraints from separate mentions. A geocoder miss retains the extracted phrase, but does not create coordinates or locality evidence.
- **FR-2 — Administrative-area locality classification:** Classify listing locality using only `Hostel.province`, `Hostel.ward`, and `Hostel.address`; hostel name is never jurisdiction evidence. Normalize Unicode (NFKD, remove combining marks, lowercase with `Locale.ROOT`), convert punctuation/symbols and whitespace runs to one space, trim, and remove recognized administrative prefixes for comparison. Compare complete normalized phrases at token boundaries, not arbitrary substrings or independently satisfied query tokens. The closed recognition evidence is only: (a) the existing supported alias/canonicalization entries used by `RuleBasedCriteriaExtractor` / `CriteriaGuard`, and (b) exact normalized names already available through existing geocoding-cache query/display data when the existing canonicalizer or a resolved requested phrase associates them. Do not invent a jurisdiction catalog, infer a jurisdiction from an arbitrary address fragment, or treat every geocoder cache place as a city/province. A cached/display phrase alone can establish equivalence to a known phrase, but is not evidence of administrative level unless existing canonicalization identifies that level. An address phrase not recognized by these sources is unknown. If multiple possible recognized parses overlap or the available data cannot establish whether a phrase is a city/province versus lower-level place, it is ambiguous; unknown or ambiguous evidence must never prove CONFLICT.

  Classification has three outcomes: MATCH, CONFLICT, INCONCLUSIVE. A complete recognized requested administrative phrase in any locality field is MATCH. CONFLICT is permitted only when a complete recognized city/province phrase differs from the requested canonical city/province; a recognized lower-level locality differing from the request is not a city conflict. A recognized conflicting city/province overrides a match elsewhere. If one field contains both requested and another recognized city/province, classify CONFLICT. If no recognized match or conflict exists, classify INCONCLUSIVE. Consequently an unfamiliar city-like phrase, a partial name, or a phrase with ambiguous administrative level is INCONCLUSIVE, not a negative proof. Examples: requested `Quy Nhon` matches `12 Le Loi, Quy Nhon`; it does not match the substring in `Quy Nhon Dong` unless that complete phrase is itself recognized as an alias for the requested locality. A province field canonically recognized as `Gia Lai` conflicts with requested `Quy Nhon` even if address says `Quy Nhon`; an unrecognized `Gia Lai`-like fragment in an address does not. A different ward under the requested city is not a city conflict.
- **FR-3 — Administrative-area eligibility and retrieval:** For an area query with a resolved bbox, SQL candidate retrieval must admit `(locality text may identify requested area) OR (valid coordinates inside bbox)` before applying any in-memory conflict veto. This must retain address-match rows with null/out-of-bbox coordinates and bbox rows with inconclusive text. Apply FR-2 classification afterward: MATCH admits regardless of coordinates; CONFLICT excludes regardless of coordinates; INCONCLUSIVE admits only valid in-bbox coordinates. For geocoder miss/no bbox, use address/locality candidates and admit only MATCH; exclude CONFLICT and INCONCLUSIVE. Text evidence is never radius evidence.
- **FR-4 — Named POI / non-administrative place behavior:** Treat a non-administrative extracted phrase as a place search only when existing `GeocodingService.resolve(...)` returns `GeoPoint`; do not add a POI-kind field or infer a kind from text. The only permitted administrative locality derivation is from `GeoPoint.displayName`: extract a complete locality phrase only if it is recognized as an administrative locality by FR-2's existing alias/canonicalizer/geocoder-cache evidence. The bbox is spatial coverage only and never supplies an administrative locality or proves an address match/conflict.

  Without explicit radius: if a valid bbox exists, admit valid-coordinate candidates inside it. Also admit FR-2 MATCH candidates only when displayName yielded a comparable administrative locality; FR-2 CONFLICT may veto only when based on recognized jurisdiction evidence. If there is no bbox but there is a valid point, do not treat the point as an implicit area or radius; admit only comparable FR-2 MATCH candidates. If neither comparable locality nor bbox exists, return no results. On geocoder miss, an extracted phrase recognized by the existing canonicalizer as an administrative area follows FR-3's geocoder-miss rule (MATCH only); otherwise return no results. Never search unconstrained inventory and never infer POI proximity from an address-only mention. With explicit radius, use FR-5 instead.
- **FR-5 — Point/radius semantics:** For an explicit radius, require a valid geocoded point and valid listing latitude/longitude, apply the existing bounding-box prefilter when a usable bbox is present, then Haversine distance `<= radiusKm`. A point without bbox uses the existing Haversine calculation without a prefilter. Geocoder miss (or invalid/missing point) means no results; do not substitute address matches or an invented center. Address evidence cannot admit or veto based on distance. Missing, one-sided, non-finite, or out-of-range listing coordinates are invalid and excluded. If the query separately contains an explicit administrative jurisdiction, FR-2 CONFLICT still vetoes a coordinate match; otherwise coordinate radius is the eligibility rule.
- **FR-6 — Candidate window and truthful totals:** Preserve `maxCandidates` as a retrieval window. After all SQL hard filters and the location candidate OR predicate, select at most `maxCandidates` posts in deterministic order `createdAt DESC, id DESC`; then classify/veto location and apply any remaining in-memory strict checks before ranking. Only this window is searchable. Existing response totals (`totalElements`, `totalPages`, `hasMore`) describe eligible posts in this fetched window and the response page derived from them, not all eligible database inventory. `hasMore` is true only when an additional page exists within that eligible window; it makes no claim that no eligible posts exist beyond the cap. Do not present window totals as exhaustive inventory totals. No response field or schema addition is permitted.
- **FR-7 — Preserve hard filters/contracts:** Public eligibility remains `PostSearchSpecifications.publicScope()` and requested hard price, area, and amenity constraints remain mandatory. Apply eligibility before ranking, RAG context, mapping, and response pagination. Keep `AiRoomSearchResponse`, `AiSearchCriteriaDto`, and `AiRoomResultDto` unchanged. `locationResolved` means geocoder resolution only; distance is reported only when valid coordinates are used by existing semantics.
- **FR-8 — MySQL comparison strategy:** Existing schema migrations set database/tables to `utf8mb4_0900_ai_ci`, an accent- and case-insensitive MySQL 8 collation. SQL locality candidate matching must use that collation for candidate inclusion; do not rely on `LOWER()` to remove Vietnamese accents. Java classification uses the FR-2 normalization for punctuation/token-boundary and conflict semantics. SQL text prefilter must be conservative (include rows matching any non-empty normalized locality phrase/alias in any of province/ward/address, with token-boundary-safe phrase matching); Java performs the authoritative classification. Do not modify schema or add generated columns/indexes in this feature.

## 5. Acceptance criteria

- **AC-1 (FR-1):** Equivalent supported aliases/case/diacritic inputs resolve to the same single phrase/constraint. Generic “khu vực” alone creates none. With two distinct explicit places, earliest mention wins; at the same start position, longest phrase wins. A phrase recognized as administrative by the existing canonicalizer remains an area query after geocoder miss; an unrecognized non-administrative phrase is not assigned POI kind merely from its wording.
- **AC-2 (FR-2):** Verify MATCH/CONFLICT/INCONCLUSIVE for: recognized requested city in province; requested city in address with unrelated street text; complete token phrase versus substring-only overlap; recognized conflicting province plus matching address; multiple recognized city mentions; a different ward under the requested city; unknown city-like phrase in address; and ambiguous/unrecognized cache/display phrase. Unknown or ambiguous locality evidence must yield INCONCLUSIVE and never CONFLICT. For example, if `Gia Lai` is not recognized in the available supported alias/canonicalizer/cache evidence as a city/province, it cannot conflict with requested `Quy Nhon` merely because it appears in an address.
- **AC-3 (FR-3):** Repository-level query with a requested-city address match and null/out-of-bbox coordinates retrieves the row; a coordinate-in-bbox row with inconclusive locality is retrieved; matching and conflicting row with in-bbox coordinates is excluded after conflict classification. On geocoder miss, only MATCH rows survive. Tests assert retrieval happens before the conflict veto.
- **AC-4 (FR-4):** Verify all: (a) POI result with bbox admits valid in-bbox coordinates; (b) FR-2 MATCH for a locality recognized from `GeoPoint.displayName` admits a missing/out-of-bbox-coordinate listing; (c) only recognized jurisdiction conflict can veto an in-bbox result; (d) point-only result with comparable displayName locality admits only locality MATCH candidates and does not use the point as a radius; (e) point-only without comparable locality returns empty; (f) bbox without comparable locality admits only in-bbox coordinates; (g) geocoder miss for an unrecognized/non-administrative phrase returns empty; and (h) geocoder miss for a canonicalized administrative phrase admits MATCH only. No address-only hit is described as within-distance. Concrete derivation example: `Đại học Quy Nhơn` can yield locality `Quy Nhon` only if that complete phrase occurs in displayName and is recognized by FR-2's existing evidence; the school name itself is not reduced to `Quy Nhon` by a new rule.
- **AC-5 (FR-5):** At radius 5 km, valid 4.99 km is eligible and 5.01 km is not; bbox alone cannot admit outside-radius posts. Null/one-sided/invalid listing coordinates and address-only mentions are excluded. Point with bbox applies bbox then distance; point without bbox applies distance only. Geocoder miss cannot yield radius results. Explicit recognized conflicting jurisdiction vetoes an otherwise in-radius row.
- **AC-6 (FR-6):** With `maxCandidates=2` and more than two SQL-eligible posts, only first two by `createdAt DESC, id DESC` enter classification/ranking/RAG; totals and `hasMore` reflect only eligible posts among those two. Tests explicitly cover fewer and more than the cap and verify no exhaustive-total claim in behavior/documentation.
- **AC-7 (FR-7):** Unpublished post, unavailable room, inactive hostel, or other hard-filter failure is absent. Result and RAG candidates are location-eligible only. DTO serialization and location flags remain unchanged; address-only inclusion never fabricates distance.
- **AC-8 (FR-8):** Against the configured MySQL schema, SQL candidate matching returns accent/case variants such as `Hồ Chí Minh` for `ho chi minh`; Java classification handles punctuation variants and rejects substring-only matches. Run repository integration verification on MySQL using `utf8mb4_0900_ai_ci`; do not treat an H2-only result as proof of collation behavior.

## 6. Data and API contract

- No endpoint, request/response DTO, or database schema changes.
- Existing source fields: `Hostel.address`, `Hostel.ward`, `Hostel.province`, `Hostel.latitude`, and `Hostel.longitude` (`rentalhub-be/src/main/java/rentalhub_be/entities/Hostel.java`).
- Public eligibility is `PostSearchSpecifications.publicScope()`; candidate retrieval is currently in `AiRoomSearchService.fetch()` and uses `withinBoundingBox(...)` / `locationTextMatches(...)` in `PostSearchSpecifications`.
- Migration `rentalhub-be/src/main/resources/db/migration/V1__InitialSchema.sql` sets database and tables to `utf8mb4_0900_ai_ci`; `application.properties` obtains JDBC URL from `DB_URL` and does not override collation. SQL candidate queries must retain that configured collation behavior. No production schema alteration is specified.
- Candidate window totals have the limited meaning defined in FR-6; they are not inventory-wide totals.

## 7. UI/UX behaviour

No UI or UI contract change. Existing result cards/messages remain, but no returned room may contradict the defined hard eligibility rules. No new verified badge or distance claim.

## 8. Edge cases and error handling

- Blank/null locality fields; null, one-sided, invalid, non-finite, or out-of-range coordinates.
- Missing bbox, point-only geocoding, geocoder miss/unavailability, unknown/ambiguous locality, and empty candidate window: follow FR-3/4/5 conservative fallback; never relax to unconstrained inventory or convert unknown/ambiguous evidence into conflict proof.
- Multiple or overlapping place phrases; conflicting fields; matching low-level locality with conflicting province; punctuation, whitespace, aliases, accents, and case.
- Candidate cap reached: totals remain window-scoped; no assertion that later database rows were checked.
- Empty eligible set: return empty results and zero eligible-window totals.

## 9. Reuse plan

- Extend `rentalhub-be/src/main/java/rentalhub_be/ai/search/AiRoomSearchService.java` so the retrieval candidate predicate is address/locality-match OR bbox-match for relevant city/POI queries, with locality conflict classification before ranking.
- Reuse `GeocodingService.resolve(...)`, existing `GeoPoint.displayName`/bbox, available geocoding-cache data, `GeoUtil`, and radius Haversine logic. Do not add POI kinds, administrative datasets, cache fields, or schema.
- Reuse `VietnameseTextNormalizer`, `RuleBasedCriteriaExtractor`, and `CriteriaGuard`; add only focused deterministic locality classification to the existing search path.
- Reuse `PostSearchSpecifications.publicScope()`, hard filters, and candidate ordering/cap. Do not add schema fields or migrations.
- Keep vector retrieval as relevance only, never location evidence.

## 10. Non-functional requirements

- Identical request and database state produce identical location outcomes and candidate-window ordering.
- No per-candidate geocoder calls; no new full-query or personally identifying location logs.
- SQL text prefilter must avoid arbitrary broad in-memory full-inventory scans; retrieval remains bounded by `maxCandidates` after SQL eligibility predicates.

## 11. Test and verification plan

- Extend `AiRoomSearchServiceTest` for matching-but-outside/missing coordinates, conflict veto, inconclusive bbox fallback, named POIs with/without radius and geocoder miss, RAG exclusion, empty behavior, hard filters, and bounded totals.
- Add locality classifier/extractor tests for field precedence, multiple/conflicting localities, token boundaries, aliases, punctuation, and deterministic extraction tie-breaking.
- Add repository integration tests against MySQL configured with `utf8mb4_0900_ai_ci` for accented/case-insensitive SQL candidate inclusion and OR-before-conflict behavior. Existing migration states collation but application runtime collation is inherited via `DB_URL`; verification must run with the configured deployment MySQL settings, not assume H2 equivalence.
- Verify the SQL candidate limit/order and eligible-window total semantics at `maxCandidates` boundaries.
- Run `mvn -q verify` in `rentalhub-be`.

## 12. Open questions and assumptions

- Assumption: the persisted schema collation is the production target: migrations explicitly set `utf8mb4_0900_ai_ci`; the deployment JDBC configuration does not override it. If a deployment uses another collation, MySQL integration verification must identify that configuration rather than silently claiming accent-insensitive behavior.
- Assumption: named non-administrative place behavior is derived only from the existing `GeoPoint` contract. A bbox defines area eligibility; a point alone does not define an area. Address rescue requires an administrative locality explicitly recognizable from `displayName` using existing locality evidence; no kind or locality is invented from the POI name.
- Assumption: response totals are bounded-window totals because the existing retrieval pipeline caps candidates and the response contract cannot be expanded in this feature. Exhaustive inventory totals require a separate scope/API decision.
