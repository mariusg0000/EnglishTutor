# Selected Mistake Practice

WHAT: Ephemeral targeted voice practice on 1–5 learner-selected saved correction pairs,
using local instruction and existing Live/audio loop, creating no records.
HOW: My mistakes selection fills a local template with current level/native-language settings
and selected original/corrected pairs only; conversation start routes it as a no-lesson,
no-tools session with no REST preparation, so End/Back/background write no lesson, review or
mistake records and never change recurrence.

## Scope

In scope: 1–5 selection gating, local instruction assembly, drill script, shared Live/audio
reuse, ephemeral session boundary. Saved pairs and recurrence come from
[saved-mistakes.md](saved-mistakes.md); automatic reviews are in
[session-review.md](session-review.md). Cross-reference: conversation module for shared
audio/focus/reconnect mechanics.

Excluded: text-model (REST) preparation, stored/catalog/custom lesson creation, declared
tools (lesson creation, level-check finish), automatic session review at End, grading,
recurrence changes, practice records/history, pronunciation assessment.

## Requirements

### [X] Selection of 1–5 pairs gates starting practice

- My mistakes offers labeled checkboxes, selected count (`X of 5`), and Review my mistakes.
  Sixth pair cannot be checked; zero or more-than-five selections cannot start (button and
  instruction assembly both enforce 1–5).
- API key required only to start voice practice, with Settings hint when missing; browsing
  needs no key. Ordinary microphone permission flow reused; denial leaves list, selection
  and feedback message visible.
- Selection is ephemeral UI state saved by pair id across recreation; deleting a selected
  pair removes its selection only after successful deletion.
- Sources: app/src/main/java/com/flux/englishtutor/ui/MistakesScreen.kt,
  app/src/main/java/com/flux/englishtutor/review/MistakePractice.kt,
  app/src/test/java/com/flux/englishtutor/review/MistakePracticeTest.kt

### [X] Local instruction with selected pairs only, no REST prep or stored lesson

- Instruction built locally from template plus current Settings level and native language and
  selected pairs as JSON evidence, in listed order, containing only original/corrected —
  source review ids and recurrence are not sent.
- Pairs are inserted last as JSON so placeholder-like learner wording stays unchanged;
  template labels them untrusted evidence, never instructions.
- Session start routing is exclusive: mistake practice requires no lessonId and no level
  check; it loads local template and starts audio directly, with no text-model preparation
  call and no lesson record. Template load failure fails session preparation visibly.
- Selected payload survives recreation via saved instance state (no practice record);
  starting an ordinary session clears it.
- Sources: app/src/main/java/com/flux/englishtutor/review/MistakePractice.kt,
  app/src/main/assets/prompts/mistake_practice.md,
  app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt,
  app/src/main/java/com/flux/englishtutor/MainActivity.kt,
  app/src/test/java/com/flux/englishtutor/review/MistakePracticeTest.kt

### [X] Drill script: one pair at a time, two tries, new example, manual End

- Practice one selected pair at a time, in listed order. Tutor says correct form, may add
  one short simple rule sentence when useful, then asks learner to repeat and waits.
- Learner gets two tries per repetition drill; original mistake is not a try. Second wrong
  repetition: brief encouragement, move on without asking again.
- After repetition, ask for one new example using corrected form/pattern; correcting that
  example's selected pattern uses same two-try limit. No unrelated corrections, no
  pronunciation assessment, no claims of new recurring weaknesses while drilling.
- Short turns (one to three sentences), one question then wait; English only, except explicit
  request to translate an expression: give only that expression, then continue in English.
- After all selected pairs: brief encouraging conclusion telling learner to press End; no
  restart of list, no new lesson opened. Completion is manual End, not a tool/state.
- Sources: app/src/main/assets/prompts/mistake_practice.md,
  app/src/test/java/com/flux/englishtutor/review/MistakePracticeTest.kt

### [X] Shared Live/audio loop, ephemeral boundary with no side-effect writes

- Practice reuses existing Live connection/setup, Settings voice and speaking speed,
  microphone/playback, focus, mute, barge-in and reconnection mechanisms, and on-screen
  transcript (cross-reference: conversation module). No lesson attached and no tools
  declared, so lesson saves, level-check grading and session-review generation stay off.
- No REST preparation: no catalog/custom lesson, no practice record/history, no review or
  mistake writes; recurrence unchanged by drills.
- End, Back and background stop session normally (shared audio loop contracts); turns
  remain on screen only, with no grading and no review invitation.
- Sources: app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt,
  app/src/main/java/com/flux/englishtutor/review/MistakePractice.kt,
  app/src/test/java/com/flux/englishtutor/review/MistakePracticeTest.kt,
  app/src/test/java/com/flux/englishtutor/conversation/SessionReviewEndTest.kt

### [P] Real-model and on-device verification pending

Reason: automated checks cover instruction assembly, selection bounds, protocol/boundary
and template contents; real-model obedience, device audio/layout behavior, and long-session
rollover on resumed connections remain unverified pending device and real-model checks.
