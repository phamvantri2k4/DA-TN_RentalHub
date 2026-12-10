# Spec review - FEAT-monthly-invoice-management - attempt 2

Verdict: CHANGES_REQUESTED

Checks performed:
- Read `GEMINI.md`, the complete current spec, and `reviews/spec-review-1.md`.
- Verified timezone configuration in `rentalhub-be/src/main/java/rentalhub_be/config/TimeConfig.java` (`Clock.systemDefaultZone()`), and existing period-contract resolution/payment implementation in `InvoiceServiceImpl`.
- Rechecked the revisions for collectible hostel subtotals, status-filtered summary semantics, and period month source; reviewed the remaining API, lifecycle, pagination, authorization, reuse, and test assumptions against the spec and repository references.

Findings:
- [major] spec.md:63,66,93 - Filtered summary membership and the progress formula remain contradictory/incomplete. The prose says bucket filters retain their bucket and lifecycle filters count matching eligible/invoiced rows, while the generic formula makes progress 100% for any filtered issued bucket (e.g. a PAID-only set), but AC-5 explicitly requires progress=0 for NOT_ISSUED, PENDING_UTILITY, and CANCELLED. There is also no exact rule whether `eligibleRoomCount` and `invoicedCount` under PAID/UNPAID/PARTIAL/OVERDUE filters count only rows in that collection bucket or all eligible/invoiced rows in the filtered period. - fix: Define, for ALL and each individual status, exact row membership and values for `eligibleRoomCount`, `invoicedCount`, `progressPercent`, and all four bucket counts/amounts; make the progress definition consistent with the required lifecycle/NOT_ISSUED behavior and add expected summary values for representative fixtures for every status, including CANCELLED.
- [major] spec.md:44,55,59 - Server Clock/timezone is named as authoritative, but the initial UI request must supply year/month and no mechanism is specified for the browser to learn the server's current month. A frontend test cannot infer this from an injected backend Clock; browser-local `Date` can disagree at a month boundary. - fix: Specify a concrete source/handshake for the initial period (for example, a server-returned current period or an explicit authoritative timezone plus client conversion), and define its use on first load and at month-boundary rollover; test the agreed boundary behavior.

Open questions for the human:
- None; these are contract gaps that can be resolved in the spec without a product decision beyond selecting and documenting the server-to-UI month source.
