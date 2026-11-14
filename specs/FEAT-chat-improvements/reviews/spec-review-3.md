# Spec review - FEAT-chat-improvements - attempt 3

Verdict: CHANGES_REQUESTED
Checks performed:
- Read `GEMINI.md`, the spec reviewer skill, the complete current spec, and attempt 2 report.
- Confirmed the delayed send rules now preserve the draft when the user changes conversations or edits the draft before the response (`spec.md:32, 36, 42, 57`).
- Confirmed a successful send response with missing/invalid message data is treated as a recoverable send error, retaining the draft and not changing history or preview; this is also testable in AC-3 and AC-6 (`spec.md:36, 42-43`).
- Checked readability: the spec still renders as mojibake (for example, its title appears as `HoÃ n thiá»‡n tráº£i nghiá»‡m chat`), including the requirements and acceptance criteria.
Findings:
- [major] spec.md:1-12 - The Vietnamese prose remains mojibake rather than readable Vietnamese, making the source-of-truth requirements difficult to interpret; the corruption continues throughout the document. Fix: restore readable Vietnamese text and verify the rendered UTF-8 document.
Open questions for the human:
- None.

REPORT
feature_id: FEAT-chat-improvements
stage: spec-reviewer
attempt: 3
verdict: CHANGES_REQUESTED
summary: Prior send-draft preservation and missing-message-data findings are addressed. The spec remains unreadable due to mojibake.
findings:
- [major] specs/FEAT-chat-improvements/spec.md:1-12 - Vietnamese prose remains mojibake throughout the spec - fix: restore readable Vietnamese and verify UTF-8 rendering.
evidence:
- Current spec text -> title renders as `HoÃ n thiá»‡n tráº£i nghiá»‡m chat`.
open_questions:
- None.
changed_files:
- specs/FEAT-chat-improvements/reviews/spec-review-3.md
