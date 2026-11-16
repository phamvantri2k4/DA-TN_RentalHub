# Spec review - FEAT-monthly-rent-management - attempt 3

Verdict: CHANGES_REQUESTED
Checks performed:
- Read `GEMINI.md`, the complete revised spec, and both prior review reports.
- Rechecked the prior findings against revised FRs, API contract and acceptance criteria.
- Verified `InvoiceServiceImpl.resolveContractForPeriod` and `contractCoversPeriod` for eligible contract selection and inclusive month coverage; checked invoice/payment status and supported payment methods in backend constants and request DTO.
- Reviewed the existing Angular invoice-list test to cross-check the stated renter regression flow and reuse context.
- Checked FR-to-AC mapping, API/filter/pagination semantics, totals, permissions, error handling and testability.

Findings:
- [major] spec.md:23,33,49 - The required columns/data shown in the OWNER monthly table are still not enumerated. FR-3 refers only to “các thông tin yêu cầu,” and AC-3 checks contract selection and actions but never asserts the row's displayed fields; §7 says “dense hostel table” without listing them. AC-8's nine-column assertion at 1280px is not independently verifiable without identifying those nine columns. An implementation could omit or substitute relevant room, renter, invoice, amount, balance or status information and still satisfy the stated criteria. - fix: list the exact ordered table columns and their displayed values/empty-state treatment, then assert that set in AC-3 or AC-8.

Open questions for the human:
- None; the remaining issue can be resolved by specifying the table presentation contract.
