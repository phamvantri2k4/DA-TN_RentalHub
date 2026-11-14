# Spec review - FEAT-ai-chat-history-controls - attempt 2

Verdict: CHANGES_REQUESTED
Checks performed:
- Read `GEMINI.md`, the complete revised specification, and `reviews/spec-review-1.md`.
- Verified the first review's three findings against the revised scroll formula, DELETE contract, and backend search/delete ordering requirements.
- Checked the existing frontend history restoration/scroll implementation and request sequencing in `rentalhub-fe/src/app/renter/ai-search/ai-search.ts`.
- Checked the existing authenticated AI search/history routes, principal-derived user identity, transactional search persistence, and conversation ownership/entity relationships in `rentalhub-be/src/main/java/rentalhub_be/controllers/AiSearchController.java`, `rentalhub-be/src/main/java/rentalhub_be/ai/search/AiRoomSearchService.java`, and `rentalhub-be/src/main/java/rentalhub_be/entities/AiSearchConversation.java`.
- Reviewed DELETE idempotency, authorization/isolation, transaction behavior, API errors, and concurrency acceptance/test requirements.

Findings:
- [major] spec.md:38 - The required per-user gate has no stated scope beyond “backend theo user.” A process-local lock/gate satisfies the wording and local concurrency test, but does not coordinate requests routed to different application instances; a search on another instance can persist after DELETE commits and recreate history. Since the API's correctness guarantee must hold for concurrent requests generally, the contract/test is not sufficient to ensure it in a multi-instance deployment. - fix: require coordination visible to every backend instance (for example, a database-backed per-user lock/lease or another explicitly cross-instance mechanism), and specify/test overlapping search and DELETE requests handled by separate instances, or explicitly constrain the deployment to a single instance.

Open questions for the human:
- None; the concurrency guarantee can be made implementation-independent while requiring cross-instance correctness (or explicitly limiting deployment topology).
