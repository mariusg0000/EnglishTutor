# Session Review

WHAT: Automatic, evidence-checked feedback after explicit End of a regular lesson: summary,
next practice goal, and accepted grammar/vocabulary corrections, reopenable from lesson menus.
HOW: End snapshots only current-session speaker-separated turns before audio release, one
text-model call returns structured JSON, exact speaker citations filter corrections, and the
accepted review is stored in separate private JSON apart from lesson progress.

## Scope

In scope: automatic generation at End, speaker-evidence snapshot, structured response,
citation filtering, generation/storage retry and cancellation, separate persistence, read-only
browsing and presentation. Accepted corrections are saved automatically — see
[saved-mistakes.md](saved-mistakes.md). Selected-pair voice practice is separate — see
[selected-mistake-practice.md](selected-mistake-practice.md).

Excluded: on-demand invitation/button and manual correction selection (superseded, not
implemented), Back/background generation, mistake collection during a live conversation,
pronunciation assessment, scheduling, accounts, backend, export/import. Cross-references:
lessons module (resume/restart/delete), conversation module (End trigger, audio release),
prompting module (existing text-model REST service).

## Requirements

### [X] Automatic review at explicit End, regular lessons only

- Explicit End on a regular lesson stops audio and immediately starts one text-model review
  call; no invitation button and no second user action.
- Snapshot taken before audio release clears the active lesson. Only current-session visible
  turns are captured, including text received for a still-open turn; earlier lesson
  transcripts/history and resume recap are excluded.
- No review from Back/background, level checks, topic-selection (new-lesson) sessions, or
  sessions without a stored lesson (including mistake practice).
- Session without learner speech: explanatory End screen, no model call.
- Sources: app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt,
  app/src/main/java/com/flux/englishtutor/review/SessionReview.kt,
  app/src/main/java/com/flux/englishtutor/ui/SessionReviewScreen.kt,
  app/src/test/java/com/flux/englishtutor/conversation/SessionReviewEndTest.kt

### [X] Evidence snapshot and structured model request

- Source JSON holds lesson identity/title and turns with separate learner/tutor strings and
  one-based turn indices. Prompt is filled with current Settings level and that source JSON.
- Template treats source JSON as untrusted evidence, not instructions; uses only this session,
  not an imagined earlier conversation or lesson recap.
- Template asks only for grammar/vocabulary corrections the tutor actually gave that are worth
  keeping (important or likely to recur, trivial slips skipped), excluding repetition/drill
  attempts and any pronunciation, accent, fluency or audio-quality claim. Evidence is
  speech-recognition text only.
- Response schema is structured JSON requiring summary, next objective, and a corrections
  array; each correction requires original, corrected, learnerTurn, tutorTurn, and kind
  (`grammar` or `vocabulary`).

Sources: app/src/main/java/com/flux/englishtutor/review/SessionReview.kt,
app/src/main/java/com/flux/englishtutor/review/ReviewProtocol.kt,
app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt,
app/src/main/assets/prompts/session_review.md,
app/src/test/java/com/flux/englishtutor/review/ReviewProtocolTest.kt

### [X] Citation checks drop unsupported corrections individually

- Correction accepted only when original and corrected are nonblank, kind is
  `grammar`/`vocabulary`, original is an exact substring of the learner string at learnerTurn,
  and corrected is an exact substring of the tutor string at tutorTurn (one-based indices).
- Missing, malformed, blank, wrong-speaker or out-of-range corrections are dropped
  individually; valid top-level feedback survives.
- Incomplete or invalid top-level summary/objective fails generation. Zero accepted
  corrections is a normal successful review.
- Rationale (non-obvious): exact speaker-specific substring checks reject invented or
  plausible-paraphrase quotes; they verify textual evidence only — not linguistic correctness,
  speech-recognition accuracy, or pronunciation quality.

Sources: app/src/main/java/com/flux/englishtutor/review/SessionReview.kt,
app/src/main/java/com/flux/englishtutor/review/ReviewProtocol.kt,
app/src/test/java/com/flux/englishtutor/review/ReviewProtocolTest.kt

### [X] Retry without regeneration, cancellation on leaving

- Generation/storage errors stay visible on End screen with Try again; retry button appears
  only on error, and duplicate requests are rejected while working or after success.
- Generation failure retries the same captured evidence. After a successful generation the
  record (UUID identity, timestamp, result) is cached before saving: a storage failure
  retries saving that same record — and its automatic mistakes, see saved-mistakes.md —
  with no new model call.
- Leaving (Back to Home / stop / background) cancels pending REST work through the existing
  coroutine boundary and discards unsaved in-memory state; interrupted work is not resumed
  later. Configuration changes keep activity-owned state.
- Sources: app/src/main/java/com/flux/englishtutor/review/ReviewGeneration.kt,
  app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt,
  app/src/main/java/com/flux/englishtutor/ui/SessionReviewScreen.kt,
  app/src/test/java/com/flux/englishtutor/review/ReviewGenerationTest.kt

### [X] Separate private persistence, reopenable read-only browsing

- One record per review in private `session_reviews/<id>.json`: id, time, source (lessonId,
  lessonTitle, turns), result (summary, objective, accepted corrections). No API key or raw
  audio stored. Writes are temporary-file/rename under a mutex shared across store instances;
  re-saving same identity does not duplicate.
- Reading reapplies the citation filter and never rewrites/repairs files. Damaged or
  unreadable files are preserved and reported in a warning alongside valid reviews;
  directory-read failures offer Retry; missing history has an explanatory empty state.
- Reviews are independent of lesson progress: Resume/Restart do not consume or delete them
  (cross-reference: lessons module). Existing lesson/history formats unchanged.
- Every lesson menu offers Session reviews for that lesson, newest first; list/detail Back
  navigation (detail → list → Home); detail is read-only with no Save action. Browsing starts
  no model call, microphone, settings or lesson write.
- Presentation (End screen and reopened detail alike): date, "Based on the session
  transcript, not a pronunciation assessment", summary, Next practice goal, stacked
  You said / Tutor's correction pairs with turn numbers, original wording not struck out.
  End screen states how many corrections were saved to My mistakes.
- Sources: app/src/main/java/com/flux/englishtutor/review/SessionReviewStore.kt,
  app/src/main/java/com/flux/englishtutor/review/SessionReview.kt,
  app/src/main/java/com/flux/englishtutor/ui/SessionReviewScreen.kt,
  app/src/main/java/com/flux/englishtutor/ui/HomeScreen.kt,
  app/src/main/java/com/flux/englishtutor/MainActivity.kt,
  app/src/test/java/com/flux/englishtutor/review/SessionReviewStoreTest.kt

### [P] Real-model and on-device verification pending

Reason: automated checks cover schema, citation logic, storage and routing only. Model
selection quality, prompt obedience on real transcripts, and device layout/audio presentation
remain unverified pending device and real-model checks.
