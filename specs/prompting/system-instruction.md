# Prompting: system instruction assembly

WHAT: Builds Live tutor system instruction per session from editable Markdown template assets.
HOW: Assets loaded from app assets; `{{name}}` placeholders filled by plain string replacement; unknown placeholders left unchanged. Editing asset changes behaviour without code change (tuning rationale in legacy specs/code comments).

## Scope

In scope: `tutor_base.md` lesson session instruction, `new_lesson.md` new-lesson voice session instruction, placeholder filling, native-language boundaries as prompt contracts.
Out of scope, cross-linked only: topic/recap text-model calls (`text-model.md` in this directory), conversation mechanics (`../conversation/conversation.md`), lesson storage/reuse/recap triggers (`../lessons/lessons.md`), `session_review.md`/`mistake_practice.md` (`../review/review.md`), `level_check.md`/`level_check_evaluation.md` (`../level-check/level-check.md`).

## Requirements

### [X] Editable template assets and placeholder filling

`Prompts` names asset paths; `load` reads asset text (missing asset: IOException); `fill` replaces every `{{key}}` occurrence, unknown placeholders stay verbatim.
Sources: app/src/main/java/com/flux/englishtutor/prompt/Prompts.kt, app/src/test/java/com/flux/englishtutor/prompt/PromptsTest.kt

### [X] Lesson system instruction assembly

Base template filled with `level`, `native_language`, `topic_instruction` (prepared lesson instruction), `recap` (empty string for new lesson). Assembled instruction contains filled level, native language, scenario section, progress section.
Sources: app/src/main/java/com/flux/englishtutor/prompt/Prompts.kt, app/src/main/assets/prompts/tutor_base.md, app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt, app/src/test/java/com/flux/englishtutor/prompt/PromptsTest.kt

### [X] Tutor voice and turn style (prompt contract)

Friendly patient tutor; natural speech; calm clear pace with short pauses between sentences; turns normally 1–3 sentences (correction turn may be longer); let learner finish; English only except native-language help below. Same calm/clear/short-pause style in new-lesson template.
Sources: app/src/main/assets/prompts/tutor_base.md, app/src/main/assets/prompts/new_lesson.md, app/src/test/java/com/flux/englishtutor/prompt/PromptsTest.kt

### [X] Per-turn correction decision order

After each learner turn, in order: 1) practice/free turn (repeating correction/rephrase, answering check/revisit, or teaching step 5) — do not correct/rephrase anything else, continue current step; 2) important mistake (grammar, vocabulary, word choice, clearly audible mispronunciation) — single most important only, teach via teaching cycle, ignore minor slips not hurting understanding unless repeated; 3) unnatural word order/phrasing with no important mistake — rephrase every time, never treated as minor slip; 4) otherwise normal reply.
Sources: app/src/main/assets/prompts/tutor_base.md, app/src/test/java/com/flux/englishtutor/prompt/PromptsTest.kt

### [X] Teaching correction cycle for one important mistake

Six numbered steps: 1 correct form (learner sentence or corrected part if long; whole sentence correct+natural if also unnaturally phrased); 2 explanation 1–2 simple sentences at learner level contrasting learner form with correct form (fixed expression called out); 3 repetition, stop and wait — two tries, original mistake not a try, first wrong: repeat correct form slowly/in short parts and ask once more, second wrong: encourage, skip step 4, go to step 5, point not mastered; 4 check question needing same pattern, stop/wait — correct: brief praise, wrong: correct form once with no further try, point not mastered, then go to step 5; 5 free turn — next learner turn not corrected/rephrased, not even clear grammar mistake unless hard to understand, reply to meaning; 6 revisit only if point not mastered: in reply to free turn ask question needing point, praise correct use briefly or state correct form once. After step 5/6 correction finished, normal correction resumes.
Rationale: numbered steps, not separate bullets — Live API tests followed numbered cycle reliably; separate-bullet free turn held 0–1/3 runs vs 2/3 as step. Free turn/revisit are best-effort prompt contracts (free turn 2/3, revisit at most 1/3 in 2026-11-23 tests), not code-enforced.
Sources: app/src/main/assets/prompts/tutor_base.md, app/src/test/java/com/flux/englishtutor/prompt/PromptsTest.kt

### [X] Light rephrase for unnatural phrasing

Whole learner sentence in natural form keeping learner words (most-needed sentence only if several); optional one-sentence rule only if simple rule explains; repetition with two tries (original sentence not a try; second wrong: encourage, no third ask); then reply to meaning and continue. No check question, free turn, or revisit after rephrase.
Rationale: phrasing issues frequent; full teaching cycle per rephrase would turn lesson into drills (decision 2026-11-25).
Sources: app/src/main/assets/prompts/tutor_base.md, app/src/test/java/com/flux/englishtutor/prompt/PromptsTest.kt

### [X] Role-play handling inside corrections

In role-play, step out of role briefly for teaching steps 1–3 and rephrase steps 1–3, then return to role; ask check and revisit questions from within scenario where possible; continue scenario.
Sources: app/src/main/assets/prompts/tutor_base.md, app/src/test/java/com/flux/englishtutor/prompt/PromptsTest.kt

### [X] Native-language boundaries in English conversation

Speak/tutor in English. If learner does not understand or cannot express something: first rephrase more simply in English. If learner explicitly asks how to say something in English or what expression means: give only that expression, then continue in English immediately. Never switch conversation to native language. In role-play give help from within role where possible.
Sources: app/src/main/assets/prompts/tutor_base.md

### [X] A1–A2 single native-language explanation rule

Prompt condition uses filled level: only if level is A1 or A2 and learner does not understand English explanation (says so, or asks in native language), give explanation once in one short native-language sentence, then continue correction in English. At any other level, explain only in English.
Rationale: grammar explanation in English may not be understood at A1–A2; higher levels English-only keeps immersion; naming filled level avoids model inferring threshold (API tests: A2 Romanian, B2 English, every run).
Sources: app/src/main/assets/prompts/tutor_base.md, app/src/test/java/com/flux/englishtutor/prompt/PromptsTest.kt

### [X] Session start: Start and Resume kickoffs

Fresh connection receives `Start` (no recap) or `Resume` (lesson has recap); tutor does not mention kickoff message. `Start`: begin immediately with scenario opening line. `Resume`: do not repeat opening line; first turn: 1 welcome back + one short sentence recalling last practice, 2 warm-up — if progress section lists mistakes, pick one and ask one quick question needing its correct form, then stop/wait; if no mistakes listed, skip warm-up and continue scenario from where stopped. After warm-up answer: brief praise if correct, correct form once with no another try if wrong, then continue scenario.
Sources: app/src/main/assets/prompts/tutor_base.md, app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt, app/src/test/java/com/flux/englishtutor/prompt/PromptsTest.kt

### [X] Scenario and progress sections

Filled `topic_instruction` placed under Scenario heading; filled `recap` (empty for new lesson) placed under Progress from earlier sessions heading at end of base template.
Sources: app/src/main/assets/prompts/tutor_base.md, app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt

### [X] New-lesson voice session instruction

`new_lesson.md` filled with `level`, `native_language`. On `Start` (not mentioned aloud): greet in one short sentence, ask what learner wants to practice (topic or real-life role-play); if too vague, one short follow-up, at most two questions total. As soon as request known: one short sentence, then call `create_lesson` with `topic` in learner own words/language untranslated and `details` (extra wishes) untranslated, omitted if none. On tool error: say briefly lesson could not be prepared, ask try again or choose another topic. Never mention functions/tools/technical details aloud; do not start lesson; do not correct mistakes; learner may answer in native language, tutor understands but always replies in English; turns 1–2 short sentences.
Sources: app/src/main/assets/prompts/new_lesson.md, app/src/main/java/com/flux/englishtutor/prompt/Prompts.kt, app/src/test/java/com/flux/englishtutor/prompt/PromptsTest.kt

### [P] Key phrases before role-play

Reason: deferred in 2026-11-23 teaching-cycle decision; absent from `tutor_base.md` and `topic_preparation.md` in verified code/assets. Not a current requirement.
