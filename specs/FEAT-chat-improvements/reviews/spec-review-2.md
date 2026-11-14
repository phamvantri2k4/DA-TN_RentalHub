# Spec review - FEAT-chat-improvements - attempt 2

Verdict: CHANGES_REQUESTED
Checks performed:
- Read `GEMINI.md`, the complete revised spec, the attempt 1 report, and the chat component/template/styles plus `ChatStateService`.
- Verified the prior composer finding is addressed: the spec now requires a textarea, a five-line cap, internal scrolling, and Enter/Shift+Enter behavior (`spec.md:57`).
- Verified retry requirements now cover list/history errors and `postId` retry intent, preserving the original ID and list (`spec.md:36-37, 46-47`).
- Verified the revised request-generation and stale-callback rules address selection, initial history versus polling, list generations, mark-read, and send response handling (`spec.md:32, 42, 64-65`).
- Checked the spec's encoding by inspecting raw bytes and decoding as UTF-8; the file is technically UTF-8 but its Vietnamese text is double-encoded mojibake (for example, the title renders as `HoÃ n thiá»‡n...`).
Findings:
- [major] spec.md:1-12 - The Vietnamese prose is mojibake rather than readable Vietnamese, despite valid UTF-8 bytes. This affects the problem statement and user/use-case definitions, and the same corruption continues through the requirements, acceptance criteria, and remaining sections; readers cannot reliably interpret the source-of-truth requirements. Fix: restore the intended Vietnamese text and verify the document renders as readable UTF-8 without mojibake.
- [major] spec.md:32, 42, 67 - The send race rules do not say whether a send success may clear a draft entered after the request began, such as after the user switches to another conversation while the first send is pending. The shared service currently has one global `draft` and clears it unconditionally on success (`chat-state.service.ts:117`); under the specified switch-during-send case, this can erase newer text. Fix: define draft ownership/snapshot semantics so a response only clears the draft text it submitted or otherwise cannot clear text entered for a later conversation.
- [major] spec.md:36-37, 67 - The edge-case list names an API success response with missing data but specifies no outcome. FR-6 requires clearing the draft, adding one message, and updating the preview on success, but the message ID/content needed for those effects may be absent; the current service silently clears the draft and skips the message/preview update when `res.data` is empty (`chat-state.service.ts:117-128`). Fix: define the missing-payload behavior (for example, treat it as a send failure and retain the draft, or explicitly reconcile by reloading state) and cover it in an AC.
Open questions for the human:
- None.
