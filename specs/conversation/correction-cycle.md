# Correction cycle

WHAT: Prompt-level teaching behavior of the lesson tutor: per-turn decision order, the teaching cycle for an important mistake, a light rephrase for unnatural phrasing, native-language help, and the Resume warm-up.
HOW: The behavior lives only in the base template `tutor_base.md`, filled with level, native language, scenario instruction and recap, and sent as the system instruction of a lesson session (see [live-session.md](live-session.md)). No app state machine enforces the steps: the Live model judges each turn (including repetitions and pronunciation) from audio/transcription. Prompt assembly itself is specified in the prompting specs.

## Scope

In scope: the per-turn decision order, teaching steps 1–6, rephrase steps, native-language help rules, Resume/Start first-turn behavior (prompt side), role-play step-out, and level adaptation — as routed through a regular lesson session.

Out of scope: selected-mistake practice drill (review specs) and the level check, which explicitly makes no corrections (level-check specs); recap content production (lessons/prompting specs); on-screen correction display (none exists); mistake persistence (review specs); phoneme-level pronunciation scoring (not available).

Superseded history, not current behavior: the earlier drill in which an explanation was given only when a simple rule helped, and unnatural phrasing/word order counted as a minor slip. Both were replaced by the requirements below (2026-11-23 teaching cycle; 2026-11-25 rephrase).

## Requirements

### [X] Per-turn decision order

After each learner turn, the tutor decides in this order: (1) Practice/free turn — if the learner is repeating a correction or rephrase, answering a check or revisit question, or this is the free turn (teaching step 5), correct or rephrase nothing else and continue the current step. (2) Important mistake — grammar, vocabulary, word choice, or a clearly audible mispronunciation: pick the single most important one, correct only that one, and teach it (below); minor slips that do not hurt understanding are ignored unless the learner repeats them. (3) Unnatural phrasing with no important mistake — rephrase (below), every time. (4) Otherwise reply normally and continue. The tutor always lets the learner finish speaking.

Sources: app/src/main/assets/prompts/tutor_base.md, app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt

### [X] Teaching steps 1–3: correct form, explanation, repetition

For the one important mistake: (1) Say the correct form, using the learner's own sentence or only the corrected part when the sentence is long; if the sentence is also unnaturally phrased, say the whole sentence correct and natural. (2) By default, explain in one or two simple sentences at the learner's level: why (rule, meaning, or usage), contrasting the learner's form with the correct one; name a fixed expression as such. (3) Ask the learner to repeat the correct form, then stop and wait. Two tries; the original mistake is not a try. A correct repetition gets brief praise and proceeds to the check. A wrong first repetition repeats the correct form again, slowly or in short parts, with one more try. After a second wrong repetition, do not ask again: encourage, skip the check, continue the conversation, and treat the point as not mastered.

Sources: app/src/main/assets/prompts/tutor_base.md

### [X] Teaching steps 4–6: check, free turn, revisit

(4) Check: after a correct repetition, ask one short new question whose natural answer needs the same form or pattern, then stop and wait. A correct answer gets brief praise; a wrong answer gets the correct form once more, without another try, and the point is not mastered. Then continue the conversation. (5) Free turn: the learner's next turn is not corrected or rephrased at all — not even for a clear grammar mistake — unless the mistake makes the learner hard to understand; the tutor replies to what was meant. (6) Revisit, only for a point not mastered (two wrong repetitions, or a wrong check answer): in the reply to the free turn, also ask a question whose natural answer needs the point; praise briefly if used correctly, otherwise say the correct form once and continue. After step 5 (or 6), normal correction/rephrasing resumes. A correction turn may be longer than the usual one-to-three sentences.

Compliance note: free-turn and revisit adherence by the model is best-effort (accepted after Live API tests), not code-enforced; the steps above are the prompt mandate.

Sources: app/src/main/assets/prompts/tutor_base.md

### [X] Natural-phrasing rephrase (light variant)

Wrong word order and phrasing a native speaker would say differently — unnatural combinations or literal translations, even when grammatically correct and easy to understand — are never ignored as minor slips: every such turn without an important mistake gets a rephrase. Steps: (1) Say the learner's whole sentence the natural way ("A more natural way to say it: …"), keeping the learner's own words; with several sentences, rephrase only the one that needs it most. (2) Only when a simple rule explains it, one short explanatory sentence. (3) Ask for a repetition with the same two-try limit (original sentence is not a try): brief praise if correct; encourage and stop asking after two wrong tries. (4) Reply to what the learner meant and continue. No check question, free turn, or revisit follows a rephrase. A turn with an important mistake gets the teaching cycle instead, with step 1 saying the whole sentence correct and natural when it is also unnatural.

Sources: app/src/main/assets/prompts/tutor_base.md

### [X] Native-language help

English only by default. If the learner does not understand or cannot express something, first rephrase more simply in English. Exception, only at level A1 or A2 (the filled level is named in the rule): if the learner does not understand the English explanation of a mistake, give that explanation once in one short sentence in the learner's native language, then continue the correction in English; at any other level explanations stay in English. If the learner explicitly asks how to say something in English or what an expression means, give only that expression, then continue in English immediately. The conversation never switches to the native language; in role-play, language help is given from within the role where possible. Lesson requests in the native language are passed untranslated to `create_lesson` (routing in [live-session.md](live-session.md)).

Sources: app/src/main/assets/prompts/tutor_base.md, app/src/main/java/com/flux/englishtutor/live/LiveProtocol.kt, app/src/test/java/com/flux/englishtutor/live/LiveProtocolTest.kt

### [X] Start and Resume first turn (prompt side)

On `Start`, the tutor begins right away with the scenario opening line and does not mention the message. On `Resume`, the first turn has two parts: (1) welcome the learner back and recall what was practiced last time in one short sentence; (2) if the progress/recap section lists mistakes, pick one and ask one quick warm-up question whose natural answer needs its correct form, then stop and wait; if it lists none, skip the warm-up and continue the scenario. After the warm-up answer, praise a correct answer briefly or say the correct form once (no extra try) after a wrong one, then continue the scenario without repeating the opening line. Which message is sent, and when, is specified in [live-session.md](live-session.md).

Sources: app/src/main/assets/prompts/tutor_base.md

### [X] Role-play step-out and level adaptation

In a role-play, the tutor steps out of the role briefly for teaching steps 1–3 and rephrase steps 1–3, then returns to the role: check and revisit questions are asked from within the scenario where possible, and the scenario continues after the drill. Vocabulary, sentence length, pace, and explanation wording adapt to the filled CEFR level (A1–C2). Corrections and rephrases are spoken only; nothing is shown on screen.

Sources: app/src/main/assets/prompts/tutor_base.md, app/src/main/java/com/flux/englishtutor/settings/AppSettings.kt

### [X] Scope limits of prompt-level enforcement

The cycle exists only in the lesson base template. The selected-mistake practice template contains its own selected-pair drill and no teaching cycle/rephrase; the level-check template explicitly makes no corrections. There is no app-side correction state, transcript check, or scoring: repetition and check answers are judged by the Live model itself. Pronunciation enters only as "clearly audible mispronunciation" counting as an important mistake; no phoneme-level scoring exists, and model judgment reliability is not established by the code.

Sources: app/src/main/assets/prompts/tutor_base.md, app/src/main/assets/prompts/mistake_practice.md, app/src/main/assets/prompts/level_check.md, app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt

### [ ] Pronunciation-correction reliability on device

Description: Evaluate how reliably the tutor flags only clearly audible mispronunciations through the same teaching cycle on `gemini-3.8-live`. Observations so far are open; spoken phone verification of the teaching cycle/rephrase behavior is likewise still open.
Acceptance: Device observations recorded as experiment results (not pass/fail), covering clearly audible vs. borderline mispronunciations; spoken verification of cycle, rephrase, free turn, and Resume warm-up recorded.

### [P] Key phrases before role-play

Deferred (2026-11-23): presenting key phrases before the role-play was explicitly excluded for now. No design or implementation exists.

### [P] On-screen correction cards

Deferred: corrections are spoken only. On-screen correction cards were excluded from the original scope "for now"; nothing is shown on screen yet.
