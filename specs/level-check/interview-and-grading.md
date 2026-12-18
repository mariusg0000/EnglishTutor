# Level Check Interview and Grading

WHAT: A spoken CEFR placement interview (A1–C2) without corrections: a Live tutor adapts questions to the learner, ends the session with the `finish_level_check` tool, and a text model then grades the in-memory transcript. The learner may apply the assessed level to Settings or keep the current level, and a focus lesson on recurring weaknesses is added to Home.
HOW: Home starts a dedicated level-check session in the conversation view model, using `level_check.md` as the Live system instruction and declaring only the `finish_level_check` tool. After the interview, the text model grades the transcript via a REST `generateContent` call with a required response schema; the graded result is saved as a history record and focus lesson (see [History and Persistence](history-and-persistence.md)) and shown with Apply/Keep.

## Scope

In scope: starting a check from Home, the adaptive interview, ending it by tool call or End, text-model grading and its retry, the result screen with the level choice, and creation of the focus lesson.

Cross-references: session, reconnection and audio routing are shared with [Live session](../conversation/live-session.md); the level in Settings belongs to [Settings](../app/settings.md) and the visual theme to [Brand theme and icon](../app/brand-theme-icon.md); focus-lesson opening/preparation belongs to [Lesson lifecycle](../lessons/lesson-lifecycle.md) and [Text model](../prompting/text-model.md); history storage, evaluation identity and the history browser belong to [History and Persistence](history-and-persistence.md).

Out of scope for now: see the postponed requirements below.

## Requirements

### [X] Start level check from Home

- Home shows a "Check my level" button beside the level line; it is enabled only when an API key is set.
- Starting asks for the microphone permission as for lessons; granted starts a session titled "Level check".
- The session instruction is the local `level_check.md` template filled with the level in Settings and the native language; template loading is local, with no text-model preparation and no lesson attached.
- Sources: `app/src/main/java/com/flux/englishtutor/ui/HomeScreen.kt`, `app/src/main/java/com/flux/englishtutor/MainActivity.kt`, `app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt`, `app/src/main/java/com/flux/englishtutor/prompt/Prompts.kt`, `app/src/main/assets/prompts/level_check.md`

### [X] Adaptive interview without corrections

- The tutor is an examiner, not a teacher: it never corrects, explains grammar or vocabulary, gives correct forms, or judges answers right/wrong; neutral reactions are allowed. If the learner asks how to say something, the tutor says kindly to try with their own words.
- The tutor speaks only English. If the learner speaks the native language, the tutor understands, answers in English, invites them to try in English, and does not translate.
- Interview starts at the level in Settings (which may be wrong) and adapts: after an easy, sufficiently detailed and mostly accurate answer the next question goes one level up; after struggling (very short or hesitant answers, frequent meaning-hurting errors, switching to the native language) the tutor asks one more question at the same level, and if the learner struggles again goes one level down for one or two questions to confirm. Tasks per CEFR level (A1 personal information; A2 routine/descriptions/simple past; B1 detailed past experience, plans, solving a simple problem; B2 comparing options, defending an opinion, hypotheticals; C1 abstract/professional depth, speculation, persuasion; C2 nuanced argument and counter-argument) are fixed in the template.
- One question per turn; tutor turns stay to one or two sentences. About 12–15 questions in total, from B1 up with follow-ups ("Why?", "What happened next?") so the learner speaks at length.
- Turn-taking: a pause of about a second means the learner has finished, even for a short or incomplete answer; the tutor never waits silently for more, asks a follow-up instead, does not interrupt, and does not complete sentences. If the learner does not understand, the tutor rephrases once more simply, then moves to an easier question.
- On the start message the tutor greets the learner in one short sentence, says it will have a short conversation to check their English and will not correct them, then asks the first question, without mentioning the message. It never tells the learner which level a question tests, their level, or any comment on their English.
- Conflict note: the earlier design text says only "about 12–15 questions"; the template in code also allows finishing earlier when the level is clear (learner copes at one level and struggles at the next). The template wins.
- These interview rules are prompt instructions to the Live model. Code enforces only the routing, tool, speed and transcript capture below; it does not count questions or detect corrections.
- Sources: `app/src/main/assets/prompts/level_check.md`, `app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt`
- Rationale: corrections would interrupt the test and give away answers; the Live model has no clock, so length is set in questions. The explicit about-one-second rule replaced an earlier instruction to let the learner speak at length, which left the tutor waiting in silence after short answers in the first phone test.

### [X] Session routing, speed 1.0 and in-memory transcript

- A level check is a dedicated session kind beside a lesson and a new-lesson session: no lesson is attached, no lesson instruction or recap is prepared, and the session creates no review or recap work.
- Finished turns are appended only to an in-memory check transcript as trimmed `Learner: …` / `Tutor: …` lines (blank sides omitted), which is the text later graded. During the interview nothing is saved as a lesson; the graded transcript is persisted only inside the history record (see [History and Persistence](history-and-persistence.md)).
- The tutor's audio plays at speed 1.0 regardless of the speaking-speed setting.
- Sources: `app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt`, `app/src/main/java/com/flux/englishtutor/lesson/Lesson.kt`
- Rationale: normal speed avoids measuring comprehension of artificially slowed speech.

### [X] `finish_level_check` tool ends the interview

- The Live setup declares `finish_level_check` (no parameters or arguments) only for level-check sessions. The tutor thanks the learner in one short sentence, says it is now checking the results, calls the tool, and says nothing after the call.
- The call is not answered with a tool response; the session closes after grading starts.
- On the call (only in a level-check session) the status becomes Evaluating ("Checking your level…") and microphone audio is no longer sent to the Live session. The tutor's remaining queued audio plays out, the pending open turn is appended to the check transcript, the audio/session resources are released, and grading of that transcript starts.
- Sources: `app/src/main/java/com/flux/englishtutor/live/LiveProtocol.kt`, `app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt`, `app/src/main/java/com/flux/englishtutor/ui/ConversationScreen.kt`
- Rationale: the call can arrive before the turn's end, so finishing waits for playback and saves the pending turn instead of dropping the last answer.

### [X] End, Back and leaving discard or finish by learner-answer count

- End during the interview (Listening, Speaking, Paused or Reconnecting) finishes the test only when the learner has answered at least 5 times (transcript turns with non-blank learner speech): the connection closes, playback is interrupted, and the same finish-and-grade path as the tool call runs.
- End with fewer than 5 learner answers, or outside the interview, leaves without a result and cancels the check.
- Back, the app going to the background, or leaving during grading discards the check, including any retry state (see [History and Persistence](history-and-persistence.md)); no result is shown.
- Conflict note: Back is blocked while a Settings save from Apply is in progress on the result screen; at all other times it leaves and discards.
- Sources: `app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt`, `app/src/main/java/com/flux/englishtutor/ui/ConversationScreen.kt`, `app/src/main/java/com/flux/englishtutor/MainActivity.kt`
- Rationale: a sample shorter than 5 learner answers cannot support a level, so an early End only cancels.

### [X] Text-model grading of the transcript

- Grading fills `level_check_evaluation.md` with the level in Settings, the native language and the check transcript, and calls the text model `generateContent` with a required response schema and required fields in this generation order: `summary`, `strengths`, `weaknesses`, `level` (enum A1–C2), `focus_title`, `focus_request`. Evidence is written before the level is chosen.
- Prompt grading rules: use CEFR spoken-production/interaction descriptors (range, accuracy, fluency, coherence, interaction); the level is the highest whose tasks the learner handled consistently, and the lower of two levels when evidence is between them; native-language answers and misunderstood questions count against the level of those questions; a short transcript is graded only on what it shows, with the limited evidence said in the summary. Pronunciation, intonation and most hesitations are not graded because the transcript comes from speech recognition, and an isolated odd word may be a recognition error.
- Prompt weakness rules: language-mistake weaknesses keep only groups of the same kind with at least two mistakes in different places, each point quoting two mistakes exactly with their correct forms (a point with one quote must be deleted); speaking-skill weaknesses (fluency, developing ideas, range) require the problem in most answers and quote one typical answer without a correction; at most four weaknesses, most important first; an empty list is normal. Without recurring weaknesses, `focus_request` targets the skills of the next level. `focus_title` is instructed as "Focus: " plus at most four words; `focus_request` is one or two sentences on a real-life situation needing the weak structures, then "Focus points:" with those weaknesses in short.
- Code validation on the parsed result: fields are trimmed, blank list items are dropped (empty strengths/weaknesses lists are valid), and an unknown level, a missing list, or a blank summary/`focus_title`/`focus_request` is an invalid evaluation ("The text model returned an invalid evaluation.").
- Conflict note: the design text lists `level` first and presents the weakness/title rules as grading rules; in code the wire order is evidence-before-level, and the quote-count, at-most-four, summary-length and focus-title-form rules exist only in the prompt — the parser does not enforce them, so a single-slip weakness can still slip through.
- Sources: `app/src/main/assets/prompts/level_check_evaluation.md`, `app/src/main/java/com/flux/englishtutor/prompt/TopicProtocol.kt`, `app/src/main/java/com/flux/englishtutor/prompt/TopicPreparer.kt`, `app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt`
- Rationale: grading the whole transcript at once is more consistent than the conversing Live model; models tend to over-grade, hence the lower level when in doubt and quoted evidence first.

### [X] Grading failure and Try again

- A grading or saving failure shows "Could not check your level: <reason>" with Try again and Back to Home.
- Try again re-grades the same in-memory transcript when no grade has succeeded; once grading succeeded, Try again retries only unfinished saves with the retained result and record identity, without a second grading call. Leaving discards this retry state.
- Sources: `app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt`, `app/src/main/java/com/flux/englishtutor/ui/ConversationScreen.kt`, `app/src/main/java/com/flux/englishtutor/levelcheck/LevelCheckEvaluation.kt`
- Rationale: see the retry-identity requirement in [History and Persistence](history-and-persistence.md).

### [X] Result screen and Apply/Keep level

- The result shows "Your level: <level>" with the A1–C2 scale (segments filled up to the assessed level, the assessed segment solid and bold, the Settings level outlined), a "Level in Settings: <level>" line, the summary, a "Strengths" card and a "To work on" card (each omitted when its list is empty), and an informational focus card ("Added to Home" plus the focus title) that does not open on tap.
- When assessed and current levels differ, "Keep <current>" leaves the level unchanged and "Apply <assessed>" saves the assessed level to Settings; both return Home, and Apply leaves only after the Settings save succeeds. A save failure is shown on the result with Apply available to retry (buttons are disabled while that save runs). When the levels are equal, only "Back to Home" is shown.
- Sources: `app/src/main/java/com/flux/englishtutor/ui/ConversationScreen.kt`, `app/src/main/java/com/flux/englishtutor/MainActivity.kt`
- Rationale: the learner confirms the level because the transcript-based estimate can be wrong.

### [X] Focus lesson created after grading

- After a successful grade, a voice-created lesson is saved with id `custom-<record time>` (the same millisecond identity as the history record), title `focus_title`, request `focus_request`, `custom: true`, and no instruction. It is listed on Home like any other voice-created lesson; each check adds its own, and earlier focus lessons keep their progress until the learner deletes them.
- Its instruction is prepared on first opening at the level in Settings at that time, like any other lesson (see [Lesson lifecycle](../lessons/lesson-lifecycle.md)); topic preparation turns a request ending in "Focus points:" into a scenario and goals that make the learner use those points, ending with a sentence asking the tutor to watch them in particular, without naming the points to the learner or turning practice into grammar exercises.
- Sources: `app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt`, `app/src/main/java/com/flux/englishtutor/lesson/Lesson.kt`, `app/src/main/assets/prompts/topic_preparation.md`
- Rationale: a scenario needing the weak structures keeps practice conversational instead of drill-like; preparing on first opening reuses the lessons path and follows a level applied on the result screen.

### [P] Propose a level check on first launch

- Reason: excluded for now; the check is started manually from Home.

### [P] Periodic reminders or periodic checks

- Reason: excluded for now; saved history is kept as a basis for later periodic checks, but no scheduling or reminder exists.

### [P] Feed weaknesses into all lessons

- Reason: excluded for now; weaknesses are practised only in the per-check focus lesson.

### [P] Sub-levels such as B1+

- Reason: excluded for now; levels are CEFR A1–C2 only, and other level strings are rejected when grading and when reading history.
