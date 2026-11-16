# Spec review - FEAT-monthly-invoice-management - attempt 1

Verdict: CHANGES_REQUESTED

Checks performed:
- Read `GEMINI.md` and all of `specs/FEAT-monthly-invoice-management/spec.md`.
- Verified existing invoice payment, contract-period selection, invoice detail/history, invoice creation, response-envelope, and pagination implementations in `InvoiceServiceImpl`, `InvoiceDetailController`, `InvoiceController`, `RecordPaymentRequest`, and `PageResponse`.
- Verified the existing Angular invoice list/model/service paths and the RENTER list behavior; checked endpoint and reuse claims against the repository.
- Checked FR/AC mapping, table column order, monthly selection constraints, owner scoping, RENTER preservation, payment validation/concurrency, and planned testability.

Findings:
- [major] spec.md:83 - The hostel section's “tổng cần thu từ các invoice chưa tất toán” does not define which amount is summed or how lifecycle statuses are treated. Summing invoice totals (as the existing `hostelUnpaidTotal` helper does for UNPAID/OVERDUE) overstates debt after partial payments, while including CANCELLED/PENDING_UTILITY would be misleading. - fix: Specify that the subtotal sums `remainingAmount` only for collectible invoices (and explicitly state how partial, pending-utility, and cancelled invoices are handled); add a fixture assertion for the hostel subtotal.
- [major] spec.md:63,93 - The summary is described as calculated after status filtering, but the contract does not define how `eligibleRoomCount` and `invoicedCount` behave for each status filter, especially `NOT_ISSUED` and lifecycle statuses that have rows but are not KPI buckets. AC-5 checks filter results, but not the resulting summary, so implementers can produce materially different dashboard counts. - fix: Define summary membership and each counter for ALL and every supported status (including NOT_ISSUED); add API/service assertions for filtered summary values.
- [minor] spec.md:32,44 - “Theo ngày server” does not identify the timezone used to determine the current month. Near a month boundary, a browser-local current month can differ from the server's, even though the endpoint requires the UI to supply year/month. - fix: Name the authoritative timezone/date source for the initial period and specify how the UI obtains it or how the boundary is handled; add a boundary-date test if server time is authoritative.

Open questions for the human:
- None blocking; the findings above are specification decisions that can be resolved in the document without waiting for a human response.
