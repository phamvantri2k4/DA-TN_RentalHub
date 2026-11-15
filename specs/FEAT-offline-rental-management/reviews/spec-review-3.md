# Spec review - FEAT-offline-rental-management - attempt 3

Verdict: CHANGES_REQUESTED

Checks performed:
- Read `GEMINI.md`, the complete final specification line by line, and spec reviews 1 and 2.
- Independently inspected V1, V13, V14, V15, V17, V19, and V21 (and V18 where relevant) for contract constraints/triggers, room/post synchronization, legacy assignments, and migration history.
- Inspected `RentalRequestServiceImpl`, `RentalContractServiceImpl`, `RoomServiceImpl`, `PostServiceImpl`, `RentalContract`, and `RoomTenantAssignment` for reachable lifecycle, occupancy, status, feed, assignment, and contract behavior.
- Checked `rentalhub-fe/package.json` and `app.routes.ts`, including the available Angular scripts, test setup, route guard patterns, and absence of a chart dependency.
- Rechecked the fixed human decision: MySQL/Flyway is the business-data store, Supabase is image storage only, and the feature includes full Angular/backend/database scope.
- Confirmed the attempt-2 concerns about accepted-request atomicity/reservation states, date-based occupancy and feed suppression, staged-ledger dashboard treatment, roommate linking, explicit payment allocation, ID/date/PATCH contracts, migration recovery/reporting, and native accessible charts are substantially specified in this revision.

Findings:
- [major] spec.md:39,47,60,85 - The spec asserts that existing ONLINE activation requires signatures and requires the new migration/tests to preserve that guard. This is false for the schema in this repository: V18 explicitly drops the signature requirement, and the later V19 activation trigger checks accepted matching RENT/VIEWING request and owner but contains no signature predicates. `RentalRequestServiceImpl` creates and activates contracts directly without inserting signatures. Implementing the asserted guard would therefore break the existing ONLINE acceptance/confirmation paths and contradict FR-13's promise to preserve their semantics. - fix: Correct the ONLINE activation rule and AC-1/regression tests to match the actual V18/V19 behavior (accepted matching request and owner; no signature requirement), unless a deliberate online behavior change is approved and separately specified. Keep OFFLINE activation independent of request/signature guards.

Open questions for the human:
- None. The signature mismatch is a specification correction against the checked-in migration and service behavior, not an unresolved product decision.
