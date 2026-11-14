# Code review - FEAT-chat-improvements - attempt 2

Verdict: APPROVE
Scope reviewed: current `rentalhub-fe/src/app/chat/{chat.ts,chat.html,chat.css,chat.spec.ts}`, `rentalhub-fe/src/app/services/chat-state.service.ts`, `rentalhub-fe/src/app/components/chat-widget/{chat-widget.ts,chat-widget.html,chat-widget.css}`, and the changes addressing `code-review-1.md`.

Checks performed:
- AC traceability: mapped AC-1 through AC-7 to current implementation and relevant tests below.
- Read the current relevant files, `GEMINI.md`, the full spec, all three spec-review reports, and code-review attempt 1.
- DRY: confirmed the widget embeds `ChatComponent` and shares the root `ChatStateService`; no parallel chat state was introduced.
- Clean code: checked loading/error/empty/retry handling and state ownership in the shared service.
- Correctness: checked sort fallbacks, selection/list generations, polling versus initial history, poll merging, draft preservation, mark-read failure, and postId intent cancellation/retry.
- Contract and security: the frontend uses existing chat APIs, checks returned sent-message identity, and renders text through Angular interpolation; no new contract or security issue found.
- Tests: reviewed the added focused async and postId tests; ran the focused chat suite below.
- Conventions: checked Angular signals/OnPush, responsive compact mode, and the repository's shared-service conventions.
- Gates: `npm test -- --watch=false --include=src/app/chat/chat.spec.ts` -> 27 passed. The controller reports the most recent whole frontend suite has 3 failures in unrelated `invoice-list.spec.ts` assertions; they are outside this feature scope. Earlier full suite was 247/247, frontend build succeeded with an existing 141-byte landing CSS budget warning, and backend verify passed 611/611.

Findings:
- None. The attempt 1 issues are addressed: older-page loading state and UI were removed; the header now shows static partner role information; tests cover poll A-to-B staleness, waiting for initial history, poll merge/deduplication with locally sent messages, resolving a send after switching threads, and postId retry/cancellation/duplicate prevention.

AC traceability:
- AC-1 -> `rentalhub-fe/src/app/services/chat-state.service.ts:480-519` -> `rentalhub-fe/src/app/chat/chat.spec.ts:262,396` (activity fallback, invalid timestamps, stable ties).
- AC-2 -> `chat-state.service.ts:91-110, 141-188, 318-370, 411-436` -> `chat.spec.ts:159,187,212,320,351,409,431` (selection, polling, explicit list generation, send-after-switch, mark-read and stable ordering).
- AC-3 -> `chat-state.service.ts:190-246, 354-370, 453-479` -> `chat.spec.ts:235,275,302,320,364,380` (poll dedupe, local send reconciliation, draft preservation, invalid payload and order).
- AC-4 -> `chat.html:13-86,110-120`, `chat.css:270-370,790-860` -> `chat.spec.ts:453,475,484` (search, truthful static partner role, narrow-layout back action).
- AC-5 -> shared `<app-chat [compact]="true" />` at `chat-widget.html:26-28`; compact panel sizing in `chat-widget.css:59-68,181-191`; shared state in root-provided `ChatStateService` -> supported structurally by shared component/service; no automated real-viewport widget test.
- AC-6 -> `chat.html:12-25,40-53,162-175,235-260`, `chat-state.service.ts:91-110,190-246,289-297` -> `chat.spec.ts:351,364,612,622` (list/send errors and retries, unread remains on mark-read failure; message retry path uses the selected ID).
- AC-7 -> `chat-state.service.ts:250-284,435-443` and `chat.ts:85-99` -> `chat.spec.ts:495,512` (late callback cancellation, retry uses original postId, duplicate in-flight open blocked).

Deferred minor findings (must appear in the handoff document):
- Real-browser visual verification at 320px/tablet and for the floating widget was not performed in this review; automated unit coverage and CSS sizing were inspected. Owner: unassigned.
