# Code review - FEAT-chat-improvements - attempt 1

Verdict: CHANGES_REQUESTED
Scope reviewed: `rentalhub-fe/src/app/chat/{chat.ts,chat.html,chat.css,chat.spec.ts}`, `rentalhub-fe/src/app/services/chat-state.service.ts`, and `rentalhub-fe/src/app/components/chat-widget/{chat-widget.ts,chat-widget.html,chat-widget.css}`. No earlier code review report exists.

Checks performed:
- AC traceability: mapped AC-1 through AC-7 to implementation and available chat component tests below.
- Read complete relevant component, service, template, style, and test files; read `GEMINI.md`, the complete spec, and spec-review attempts 1-3.
- DRY sweep: page and widget share `ChatComponent` and singleton `ChatStateService`; no duplicate chat-state implementation found.
- Clean code: reviewed component/service boundaries, guards, empty/error/loading states, naming, and dead paths.
- Correctness: traced list/message generations, polling, selection changes, send/draft handling, ordering, and pagination.
- Contract: request and response use existing chat endpoints and models; no backend/API changes in this frontend scope.
- Security: reviewed template rendering, image URLs, and interactive controls; no new security issue found.
- Tests: inspected `chat.spec.ts`; several core races and send paths have coverage, but polling and post-open intent races remain unproven.
- Conventions: reviewed Angular signals/OnPush, shared-service reuse, responsive compact mode, and repository conventions.
- Gates: controller ran `npm test -- --watch=false` (247 passed), `npm run build` (success; existing `landing.css` budget exceeded by 141 bytes), and backend `mvnw.cmd verify` (611 passed). Not rerun during this review.

Findings:
- [blocker] `rentalhub-fe/src/app/services/chat-state.service.ts:305` - `loadOlderMessages()` adds paging into older history even though spec section 3.2 explicitly excludes loading more history and says to work only with the currently loaded page. It changes the specified product behavior and adds state/UI/tests outside scope. Fix: remove the older-page request and its related scroll/loading/error UI, or revise scope only through the already authorized requirements path.
- [blocker] `rentalhub-fe/src/app/chat/chat.html:115` - The header shows “Hoạt động gần đây” whenever a conversation has any last message. A last message does not establish current/recent presence, and the spec FR-7 says to omit inferred activity status or show static partner information. Fix: display a static label such as the partner role/name, or omit this status line.
- [blocker] `rentalhub-fe/src/app/services/chat-state.service.ts:388` - The polling callbacks contain the list/message generation and merge rules required by AC-2/AC-3, but `chat.spec.ts` has no tests exercising stale polling responses, initial-load versus polling overlap, duplicate-free poll merge, preservation of a local sent message during polling, or a send resolving after selection changes. These are the core regression risks named in the spec and currently lack proof. Fix: add focused deferred-response tests for those paths before approval.
- [major] `rentalhub-fe/src/app/services/chat-state.service.ts:355` - The postId-open callback and retry generation guard implement AC-7, but there are no tests for retrying the original `postId`, a late callback after another conversation is selected, or preventing duplicate in-flight opens. Fix: cover these intent races in component/service tests.

AC traceability:
- AC-1 -> `chat-state.service.ts:511` -> `chat.spec.ts:182` (sorts activity timestamps; invalid timestamp and stable equal-time cases are not separately tested).
- AC-2 -> `chat-state.service.ts:408, 435` -> `chat.spec.ts:154` (selection race covered; polling, generation-list, mark-read failure, and send-after-switch subcases NOT COVERED).
- AC-3 -> `chat-state.service.ts:190, 218, 435` -> `chat.spec.ts:195, 222, 240, 256` (basic send, newer draft, invalid payload, and order covered; polling merge/local-send preservation NOT COVERED).
- AC-4 -> `chat.html:13-87, 110-119` and `chat.css:270-370, 800-875` -> `chat.spec.ts` has no search/filter, narrow-screen back navigation, or accessibility-name assertions (NOT COVERED).
- AC-5 -> shared `<app-chat [compact]="true" />` in `chat-widget.html` and compact rules in `chat.css:800-875`; `chat-widget.css:1-139` -> no widget/320px viewport test (NOT COVERED).
- AC-6 -> `chat-state.service.ts:91-110, 190-242, 259-300` and `chat.html:12-25, 53-67, 234-260` -> `chat.spec.ts:368-392` covers list error/retry and `:222-254` covers draft/error behavior; message error/retry and failed mark-read are NOT COVERED.
- AC-7 -> `chat-state.service.ts:216-258` -> no test for same-postId retry or selection cancellation (NOT COVERED).

Deferred minor findings (must appear in the handoff document):
- None.
