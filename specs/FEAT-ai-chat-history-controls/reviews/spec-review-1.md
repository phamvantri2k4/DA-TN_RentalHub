# Spec review - FEAT-ai-chat-history-controls - attempt 1

Verdict: CHANGES_REQUESTED
Checks performed:
- Read `GEMINI.md` and the complete feature specification.
- Compared the frontend history-loading, rendering, scrolling, and search-request behavior in `rentalhub-fe/src/app/renter/ai-search/ai-search.ts` and `ai-search.html`.
- Checked the current AI history/search endpoints, ownership checks, repositories, and entity relationships in `rentalhub-be/src/main/java/rentalhub_be/`.
- Checked alignment of the DELETE contract and acceptance criteria with the existing API shape and frontend concurrency behavior.

Findings:
- [major] spec.md:28 - AC-1 requires `scrollTop` to equal `scrollHeight`, which is not the browser's scroll position for an overflowing element: the maximum `scrollTop` is `scrollHeight - clientHeight` (subject to rounding). A correct `scrollToEnd` assignment is clamped by the browser, so the stated assertion is not verifiable and will fail for a normal nonzero-height viewport. - fix: specify and test `scrollTop + clientHeight` equals `scrollHeight` within the stated tolerance, or use the equivalent maximum-scroll-position formula.
- [major] spec.md:31 - AC-4 requires the new DELETE endpoint to reject another user's conversation and return 404 for a missing conversation ID, but the specified route is `DELETE /history` with no body or ID (spec.md:36); it only identifies the current principal. Those cases cannot be exercised against this endpoint and conflict with the all-history deletion contract. - fix: remove the conversation-ID cases from this DELETE acceptance criterion and retain unauthenticated/current-principal isolation checks, or explicitly define a separate ID-targeted deletion endpoint and reconcile it with the all-history-only scope.
- [major] spec.md:24 - The spec requires an in-flight search started before deletion not to recreate saved history, but only requires an atomic DELETE transaction and frontend suppression of stale responses. The existing `search` operation is independently transactional and persists messages/conversations (`AiRoomSearchService.search`); if that transaction commits after DELETE, frontend ignoring its response does not prevent it from persisting a conversation again. No serialization, cancellation, or ordering guarantee is specified. - fix: define a backend concurrency guarantee that makes deletion win over searches started before it (including how search writes are prevented/ordered), and add a backend concurrent-operation acceptance/test; frontend stale-response suppression alone is insufficient.

Open questions for the human:
- None; the findings have direct specification changes that resolve the ambiguities.
