# Prompting: text-model topic preparation and lesson recap

WHAT: Text model `gemini-3.5-flash-lite` (configurable, default) prepares lesson instruction once per applicable level and generates lesson recaps, via REST `generateContent`.
HOW: Editable meta-prompt assets filled with placeholders; structured JSON output for preparation, plain text for recap; header-only API key; 90 s timeouts; cancellable async HTTP.

## Scope

In scope: `topic_preparation.md` and `lesson_recap.md` meta-prompts, REST wire format and parsing/errors, timeout/cancellation, preparation reuse rule, recap generation triggers as they affect prompt inputs/outputs.
Out of scope, cross-linked only: system instruction assembly (`system-instruction.md` in this directory), lesson storage/creation UI flows (`../lessons/lessons.md`), level-check evaluation and session review sharing same REST boundary (`../level-check/level-check.md`, `../review/review.md`).

## Requirements

### [X] Text-model REST endpoint and model configuration

POST `https://generativelanguage.googleapis.com/v1beta/models/<model>:generateContent`. Model ID configurable in settings; default `gemini-3.5-flash-lite`. Same API key used as Live sessions.
Sources: app/src/main/java/com/flux/englishtutor/prompt/TopicProtocol.kt, app/src/main/java/com/flux/englishtutor/prompt/TopicPreparer.kt, app/src/main/java/com/flux/englishtutor/settings/AppSettings.kt, app/src/test/java/com/flux/englishtutor/prompt/TopicProtocolTest.kt

### [X] API key handling, timeouts, and error surface

API key sent only in `x-goog-api-key` header, never in URL, never logged. OkHttp call timeout and read timeout both 90 s (model may take 21–34 s and sends nothing before answering). HTTP failure: server `error.message` if present, else `HTTP <code>`, thrown as IOException. Invalid topic: `The text model returned an invalid topic.` Empty recap: `The text model returned an empty recap.`
Rationale: longer timeouts instead of fallback — calls run once per opening/preparation behind waiting state; waiting costs less than failing lesson model would have answered.
Sources: app/src/main/java/com/flux/englishtutor/prompt/TopicPreparer.kt, app/src/main/java/com/flux/englishtutor/prompt/TopicProtocol.kt, app/src/main/java/com/flux/englishtutor/prompt/HttpCall.kt, app/src/test/java/com/flux/englishtutor/prompt/HttpCallTest.kt, app/src/test/java/com/flux/englishtutor/prompt/TopicProtocolTest.kt

### [X] Leaving cancels pending REST work

REST awaited via async OkHttp callback in `suspendCancellableCoroutine`; coroutine cancellation calls underlying `Call.cancel()`, including pending body reads; late callback after cancellation ignored; response body closed on success and failure. Session release cancels preparation/recap jobs, so leaving preparation/evaluation does not leave request running to timeout. Local cancellation only, no remote-billing guarantee.
Sources: app/src/main/java/com/flux/englishtutor/prompt/HttpCall.kt, app/src/main/java/com/flux/englishtutor/prompt/TopicPreparer.kt, app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt, app/src/test/java/com/flux/englishtutor/prompt/HttpCallTest.kt

### [X] Topic preparation meta-prompt contract

`topic_preparation.md` filled with `level`, `native_language`, `topic` request (may be any language). Requests: JSON object with `title` (short English label, at most five words) and `instruction` (English prose addressed to tutor, no headings) containing tutor role, situation in 2–3 sentences, 3–5 concrete goals/questions in order, exact opening line. Real-life situation request sets up role-play: tutor plays counterpart (e.g. receptionist, interviewer, doctor), learner plays self, goals are practised tasks (e.g. booking, facilities, payment); otherwise tutor is interested conversation partner. Vocabulary/complexity suited to filled level. Apart from focus-points case, no correction/teaching rules added (given separately in base template).
Sources: app/src/main/assets/prompts/topic_preparation.md, app/src/main/java/com/flux/englishtutor/prompt/Prompts.kt, app/src/test/java/com/flux/englishtutor/prompt/PromptsTest.kt

### [X] Focus-points preparation branch

If topic request ends with `Focus points:` (level-check focus lesson), situation/goals chosen so learner naturally needs those points (e.g. past-event goals for past simple); instruction ends with one sentence asking tutor to pay particular attention to learner use of them. Focus points not named to learner; scenario not turned into grammar exercises.
Sources: app/src/main/assets/prompts/topic_preparation.md, app/src/test/java/com/flux/englishtutor/prompt/PromptsTest.kt

### [X] Structured JSON contract for topic preparation

Request: `contents[0]` role `user`, one text part = filled meta-prompt; `generationConfig.responseMimeType=application/json`; `responseSchema` OBJECT requiring STRING `title` and STRING `instruction`. Response parsing: first candidate, first part text parsed as JSON; fields trimmed; blank/missing field, non-JSON text, or other body shape invalid. Invalid preparation fails opening/creation with error, no new session starts from failed preparation.
Sources: app/src/main/java/com/flux/englishtutor/prompt/TopicProtocol.kt, app/src/main/java/com/flux/englishtutor/prompt/TopicPreparer.kt, app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt, app/src/test/java/com/flux/englishtutor/prompt/TopicProtocolTest.kt

### [X] Preparation timing and reuse (once per level, in-progress stability)

Lesson instruction prepared on first opening (voice-created lessons: at creation) and saved with lesson plus `instructionLevel` it was prepared for. Reused when saved instruction exists and (`instructionLevel` equals current settings level OR lesson in progress, `lastOpened` set); in-progress reuse keeps original `instructionLevel` at any current level. Unopened and restarted lessons (`lastOpened` cleared by restart) prepared again when level differs. Catalog lessons keep catalog title; preparation `title` names voice-created lessons (opening preparation discards returned title, uses prepared instruction only).
Rationale: level change must not replace scenario while recap describes progress in old scenario; restart is way to get fresh scenario at new level (decision 2026-11-23).
Sources: app/src/main/java/com/flux/englishtutor/lesson/Lesson.kt, app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt, app/src/main/java/com/flux/englishtutor/lesson/TextLessonCreator.kt

### [X] Lesson recap meta-prompt contract

`lesson_recap.md` filled with `level`, `native_language`, `topic_instruction`, earlier `recap` (empty after first session), `transcript` of latest session (speech-recognition text, may contain errors). Requests plain-text English note addressed to tutor (`The learner ...`), at most 300 words, exactly three parts each on own line starting with label: `Facts:` every learner/role-play fact exactly as given (copy every earlier Facts fact unchanged, add new, replace earlier only when learner corrected it; `none` when no facts), `Progress:` practiced so far including earlier note, where lesson stopped, what to continue next, `Mistakes:` recurring mistakes with correct forms. Plain text only: no title, lists, or markdown.
Rationale: rebuilt from previous recap; facts copied verbatim survive session by session so tutor does not re-ask them.
Sources: app/src/main/assets/prompts/lesson_recap.md, app/src/main/java/com/flux/englishtutor/prompt/Prompts.kt, app/src/test/java/com/flux/englishtutor/prompt/PromptsTest.kt

### [X] Plain-text recap wire contract

Recap request sends filled meta-prompt as user text part with no `generationConfig`/schema. Response parsing: first candidate, first part text trimmed; blank text or other body shape invalid, raising empty-recap IOException.
Sources: app/src/main/java/com/flux/englishtutor/prompt/TopicProtocol.kt, app/src/main/java/com/flux/englishtutor/prompt/TopicPreparer.kt, app/src/test/java/com/flux/englishtutor/prompt/TopicProtocolTest.kt

### [X] Recap generation triggers and transcript clearing

Opening a lesson with non-empty transcript folds that transcript plus earlier recap (and instruction used) into new recap before session assembly; empty transcript reuses saved recap. Regular lesson End also starts recap generation in background in separate job beside session review, silent (no progress/errors/retry to user), saving lesson with new recap and empty transcript on success. Failure at End leaves transcript saved for next opening; cancellation of background recap job on leaving is safe for same reason. Opening-path recap failure surfaces as preparation error and no session starts.
Sources: app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt, app/src/main/java/com/flux/englishtutor/lesson/Lesson.kt, app/src/main/java/com/flux/englishtutor/prompt/TopicPreparer.kt
