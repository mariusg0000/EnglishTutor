# Lessons: lifecycle, resume and creation

WHAT: On first opening a lesson's instruction is prepared by the text model with the level and native language from Settings and saved with that level. Later openings reuse it while the level matches or the lesson is in progress. Progress is kept as a per-turn transcript folded into a recap, so a lesson resumes days later from where it stopped. New lessons are created by voice or by text; lessons can be restarted and custom lessons deleted.
HOW: Opening loads the saved file or catalog entry, prepares or reuses the instruction, folds any remaining transcript into a new recap, saves instruction, instruction level, recap, empty transcript and `lastOpened`, then starts the session with "Resume" if a recap exists, otherwise "Start". Each finished turn is appended to the transcript and saved. End folds the transcript into a recap in a separate background job. Catalog, filtering and storage are in [catalog-and-store.md](catalog-and-store.md).

## Scope

In scope: instruction preparation and reuse, opening, per-turn transcript, resume with recap, recap at End, creation by voice and by text, Restart, Delete, and the session-reviews entry point on lesson cards.
Out of scope: changing topic by voice inside a lesson, and lesson completion or scoring (postponed below). Prompt templates, the Live session and review generation belong to the prompting, conversation and review modules.

## Requirements

### [X] Instruction prepared once per level, stable while in progress

Description: A lesson without a reusable instruction is prepared by the text model from its `request` and saved with `instructionLevel` set to the current Settings level. A saved instruction is reused when its `instructionLevel` equals the Settings level, or while the lesson is in progress (`lastOpened` set) at any level, keeping its own `instructionLevel`. Unopened and restarted lessons whose instruction level differs are prepared again. The current level still reaches the tutor through the base template.
Sources: app/src/main/java/com/flux/englishtutor/lesson/Lesson.kt; app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt; app/src/test/java/com/flux/englishtutor/lesson/LessonRecapTest.kt
Rationale: Re-preparing on a level change replaces the situation, goals and opening line while the recap still describes progress in the old scenario. Restart is the way to get a fresh scenario at the new level.

### [X] Opening folds remaining transcript into a new recap and saves

Description: When a lesson with a non-empty transcript is opened, the text model turns the earlier recap and the transcript since it into a new recap for the lesson's instruction. The lesson is then saved with its instruction and instruction level, the new recap (or the previous recap when the transcript was empty), an empty transcript and the current `lastOpened`. An opening or preparation failure ends the session with an error.
Sources: app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt; app/src/main/java/com/flux/englishtutor/lesson/LessonStore.kt; app/src/test/java/com/flux/englishtutor/lesson/LessonRecapTest.kt

### [X] Resume kickoff and recap in the system instruction

Description: The lesson's recap is added to the system instruction (base template handled by the prompting module). A fresh connection of a lesson with a recap sends "Resume" instead of "Start", so the tutor welcomes the learner back and continues from where the lesson stopped; a lesson without a recap sends "Start". The Live resumption handle is reset for each new app session; the local recap carries the lesson across any length of time. Reconnection inside one session is conversation-module behavior.
Sources: app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt
Rationale: With "Start" plus the recap only in the instruction, API tests reopened the scenario from the beginning; the distinct "Resume" message welcomed the learner back in every test run.

### [X] Per-turn transcript saved during the session

Description: On each finished turn, the learner and tutor transcriptions are appended to the in-memory transcript as `Learner: …` / `Tutor: …` lines (blank sides omitted, text trimmed) and the lesson is saved. A failed turn save does not stop audio: a progress-save warning is shown, and the cumulative transcript (including the unsaved turn) is saved on the next completed turn, which clears the warning. A session left mid-turn loses that turn.
Sources: app/src/main/java/com/flux/englishtutor/lesson/Lesson.kt; app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt; app/src/test/java/com/flux/englishtutor/lesson/LessonJsonTest.kt

### [X] Recap at End in the background

Description: End on a regular lesson starts, in a job separate from session-review generation, the same recap fold on the session's cumulative transcript. On success the lesson is saved with the new recap and an empty transcript, so the next opening makes no recap call. The End screen shows no recap progress or errors. A failed or cancelled recap (leaving the End screen, backgrounding, stopping) leaves the transcript saved for the opening recap. Leaving a lesson without End does not recap. An empty transcript does nothing.
Sources: app/src/main/java/com/flux/englishtutor/lesson/Lesson.kt; app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt; app/src/test/java/com/flux/englishtutor/lesson/LessonRecapTest.kt
Rationale: The recap call took 21–34 s at times and blocked reopening; at End the wait is hidden while the learner reads the review.

### [X] New lesson by voice

Description: Home's "New lesson" button (shown once an API key is set) offers "By voice" and "By text"; cancelling the choice starts neither. By voice opens a separate new-lesson session with its own template, in which the tutor asks in simple English what to practice and may receive the answer in the native language. The tutor calls `create_lesson(topic, details?)`; the request is passed untranslated as topic plus details on their own line. The app prepares title and instruction with the text model, saves the lesson as `custom-<epoch ms>` with `custom: true`, its request, instruction and current instruction level, closes the session and opens the new lesson as a fresh session ("Start"). While preparation runs, only one tool call is handled, the status is Preparing and the microphone is not sent to the Live session. On failure the error is shown, returned to the tutor as the tool's error response, and the new-lesson session continues.
Sources: app/src/main/java/com/flux/englishtutor/ui/HomeScreen.kt; app/src/main/java/com/flux/englishtutor/lesson/Lesson.kt; app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt; app/src/main/assets/prompts/new_lesson.md
Rationale: The Live system instruction is fixed at setup, so a new lesson cannot take over the session that asked for it; a separate short session keeps every lesson's scenario stable. The microphone is held so speech during the wait cannot start another turn or call.

### [X] New lesson by text

Description: "By text" opens a form accepting a nonblank request in English or the native language, with no Live topic-selection session and no microphone access in the form. Preparation uses the existing topic-preparation template and text-model service with current Settings, then saves one custom lesson (`custom-<epoch ms>`, title, trimmed request, instruction, current instruction level) before the ordinary lesson-opening microphone-permission flow runs; denying permission returns to Home and the saved lesson stays available. Blank requests and submissions without an API key are not submitted, and overlapping submissions are ignored while preparing. Preparation or save errors preserve the entered request and show a retryable error. Back, Cancel, disposal or backgrounding cancels pending work without navigating; backgrounding keeps the form input.
Sources: app/src/main/java/com/flux/englishtutor/ui/HomeScreen.kt; app/src/main/java/com/flux/englishtutor/ui/TextLessonScreen.kt; app/src/main/java/com/flux/englishtutor/lesson/TextLessonCreator.kt; app/src/test/java/com/flux/englishtutor/lesson/TextLessonCreatorTest.kt

### [X] Restart clears progress, keeps instruction

Description: Restart is offered for opened lessons in the card's overflow menu. It saves the lesson with `lastOpened`, `recap` and `transcript` cleared and the instruction and its level kept, then reloads the list, so the card shows "New", is filtered by level again, and is prepared again for a new level on next opening. A failed restart leaves the card unchanged and reports that Restart can be retried from lesson options. Restart does not delete saved session reviews or saved mistakes.
Sources: app/src/main/java/com/flux/englishtutor/lesson/Lesson.kt; app/src/main/java/com/flux/englishtutor/ui/HomeScreen.kt; app/src/main/java/com/flux/englishtutor/MainActivity.kt; app/src/test/java/com/flux/englishtutor/lesson/LessonJsonTest.kt

### [X] Delete removes custom lessons only

Description: Delete is offered only for custom lessons in the card's overflow menu; catalog lessons cannot be deleted. It removes the lesson's file through the shared store ordering and reloads the list. A failed delete leaves the card in place and reports that Delete can be retried from lesson options.
Sources: app/src/main/java/com/flux/englishtutor/ui/HomeScreen.kt; app/src/main/java/com/flux/englishtutor/lesson/LessonStore.kt; app/src/main/java/com/flux/englishtutor/MainActivity.kt; app/src/test/java/com/flux/englishtutor/lesson/LessonStoreTest.kt

### [X] Session reviews entry point from lesson menu

Description: Every lesson card's overflow menu offers "Session reviews", opening that lesson's saved reviews without starting a session. Reviews are stored separately from the progress recap: opening or resuming a lesson makes no review-generation call and does not consume reviews, and Restart does not delete them. End starts review generation automatically; review content, evidence checks, persistence and retry belong to the review module.
Sources: app/src/main/java/com/flux/englishtutor/ui/HomeScreen.kt; app/src/main/java/com/flux/englishtutor/MainActivity.kt; app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt

### [P] Changing topic by voice inside a lesson

Reason: Replaced by the separate new-lesson session in the 2026-11-02 voice-creation decision; no in-session topic switch exists in code.

### [P] Lesson completion or scoring

Reason: Excluded in the design scope; lessons have no completion state or score in code.
