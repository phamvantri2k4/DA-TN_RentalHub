# Code review - FEAT-feature-ui - attempt 1

Verdict: CHANGES_REQUESTED
Scope reviewed: `main...HEAD` (commits `8505426..0b662ca`; backend and Angular production/test changes; six branch commits). Repository settings and test suites were also inspected. This is an aggregate review because the range contains multiple features and no single matching feature spec.

Checks performed:
- AC traceability: read the monthly invoice, monthly rent, and offline rental specs; their detailed ACs do not map cleanly to this branch's changed production files, so only directly traceable dashboard, request, navigation, and storage behavior is assessed below.
- Read whole files: inspected full changed backend service/controller/repository/storage files and key dashboard, renter rooms, request list, topbar/sidebar and service files; diff was generated for all BE source and FE `src` changes.
- DRY sweep: searched request summary/read-all methods, dashboard invoice totals, new period helper names, and existing date/display utilities.
- Clean code: inspected new method names, imports, debug patterns, status handling and project conventions.
- Correctness: checked auth scope, role landing, report period handling, renter move-out/review flow, request read-all, and storage delete routing.
- Contract: compared changed API DTOs, route parameters, response models and controller annotations with service/repository behavior.
- Security: checked owner-scoped dashboard APIs, request ownership and Supabase storage configuration/URL routing.
- Tests: inspected changed FE tests and BE tests; test coverage gaps are noted below.
- Conventions: checked `GEMINI.md`, existing FE scripts, branch hygiene and committed dependency artifacts.
- Gates: `mvn -q verify`, `npm run test -- --watch=false`, `npx tsc --noEmit --pretty false`, `npm run build`, and `git diff --check`.

Findings:
- [blocker] `rentalhub-be/src/main/java/rentalhub_be/services/impl/RentalRequestServiceImpl.java:434` - `countUnread` counts every PENDING request for both roles, while the `/read-all` endpoint changes `read` flags only for OWNER (lines 471-475). Thus it neither returns a true unread count nor decreases the response after OWNER marks read, and RENTER's call is a no-op despite controller authorization for both roles. Align count queries and read-all mutations with the intended unread contract per role; add service/controller tests for both roles.
- [blocker] `rentalhub-fe/src/app/app.routes.ts:71` - `/dashboard` has no role guard, while `DashboardComponent:88-90` treats every non-ADMIN role as OWNER and calls the owner-only stats endpoint. A renter can reach this route directly and lands on a dashboard that fails with a permission error instead of being redirected to `/`. Add a role-aware dashboard guard (ADMIN/OWNER only) and a route test.
- [blocker] `rentalhub-fe/src/app/dashboard/dashboard.ts:388` - Each 10-second poll and period change starts another stats request with no sequence check or cancellation. A slow response for the previous date range can arrive after the new-range response and replace the selected report with stale data. Use `switchMap`/request cancellation or a monotonically increasing request id and test rapid period changes.
- [major] `rentalhub-be/src/main/java/rentalhub_be/services/impl/DashboardStatsServiceImpl.java:343` - Dashboard totals load every matching invoice entity via `findByStatus(...).stream()` and aggregate in application memory; this is repeated for owner/system collected and outstanding totals while dashboard polling occurs every 10 seconds. Large invoice histories create avoidable memory use and database load. Replace with owner-scoped SQL aggregate queries and verify query counts/aggregation in tests.
- [major] `node_modules/.package-lock.json:1` - Commit `8505426` tracks the root `node_modules/` dependency tree (710 dependency files in the commit), contrary to the repository rule against committing dependency directories. Remove tracked dependency artifacts from the repository and retain package manifests/lockfiles only.
- [major] `rentalhub-be/src/main/java/rentalhub_be/services/impl/SupabaseStorageClient.java:1` - The newly introduced HTTP/storage client has no direct tests in `rentalhub-be/src/test`; only higher-level room-image service behavior is tested. URL encoding, upload/delete HTTP contract, error status handling, invalid configuration and object-key/path cases are unverified for security-sensitive file handling. Add focused client tests using a mock HTTP server/client and cover those cases.
- [major] `rentalhub-fe/src/app/dashboard/dashboard.ts:100` - Report date presets, custom-range validation/requests, comparison deltas and chart rendering were introduced without a dashboard component spec (no changed `dashboard.spec.ts`). Existing tests do not prove range boundaries, reversed dates, stale response suppression, empty report, or error/retry behavior. Add component tests covering those branches and the admin/owner API contract.

AC traceability:
- Dashboard report presets/custom dates/comparison/12-month trend -> `rentalhub-fe/src/app/dashboard/dashboard.ts:98` and `dashboard.html:37` -> NOT COVERED by a dashboard component test.
- Request type tabs and move-out flow -> `rentalhub-be/src/main/java/rentalhub_be/services/impl/RentalRequestServiceImpl.java:197`, `rentalhub-fe/src/app/rental-requests/rental-request-list/rental-request-list.ts`, `rentalhub-fe/src/app/renter/my-rooms/my-rooms.ts` -> partial service/component coverage in `RentalRequestServiceImplTest`, `rental-request-list.spec.ts`, and `my-rooms.spec.ts`; renter mark-all-read behavior is incorrect (finding above).
- ADMIN/OWNER dashboard landing -> `rentalhub-fe/src/app/utils/navigation/role-landing.ts:4` -> `role-landing.spec.ts`.
- Supabase image storage configuration/upload routing -> `rentalhub-be/src/main/java/rentalhub_be/services/impl/SupabaseStorageClient.java` and storage service tests -> client behavior NOT COVERED directly (finding above).
- Monthly invoice management ACs -> the branch does not implement the specified owner monthly-management endpoint/component behavior; the branch changes only invoice styling and report aggregation. Not assessed as a missing requirement for this aggregate branch scope because the available specs are not clearly assigned to these commits.
- Offline rental management ACs -> no offline rental implementation appears in this branch diff; not assessed as a missing requirement for this branch scope.

Deferred minor findings (must appear in the handoff document):
- No separate minor findings deferred.
