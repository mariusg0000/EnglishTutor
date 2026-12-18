# Specifications

Legend: `[X]` implemented · `[ ]` planned · `[~]` partial or mixed · `[P]` postponed.

## app

- [X] [app/brand-theme-icon.md](app/brand-theme-icon.md) — Fixed light/dark brand palette, bundled font and adaptive launcher icon.
  Keywords: brand, theme, palette, typography, icon, launcher, shapes, dark-mode, light-mode, monochrome
- [X] [app/build-versioning.md](app/build-versioning.md) — Single-module Gradle build and semantic versioning derived from `version.properties`.
  Keywords: gradle, android, build, versioning, semver, version-code, sdk, kotlin, plugin, wrapper
- [X] [app/settings.md](app/settings.md) — User settings for level, language, voice, speaking speed, model IDs, and encrypted on-device API key storage.
  Keywords: settings, api-key, encryption, level, language, voice, speaking-speed, models, keystore, datastore
- [X] [app/shell-navigation.md](app/shell-navigation.md) — Single-activity shell with screen-state navigation and microphone-permission plumbing.
  Keywords: shell, navigation, activity, screens, destinations, permission, microphone, routing, entry, callbacks

## conversation

- [~] [conversation/correction-cycle.md](conversation/correction-cycle.md) — Prompt-level teaching cycle for mistakes, light rephrase, native-language help, and resume warm-up behavior.
  Keywords: corrections, teaching, mistakes, rephrase, repetition, explanation, native-language, free-turn, warm-up, pronunciation
- [~] [conversation/live-session.md](conversation/live-session.md) — Live voice session lifecycle, audio loop, routing, resumption, reconnection, and on-screen transcript.
  Keywords: live, session, audio, routing, resumption, reconnection, transcript, barge-in, mute, compression

## lessons

- [~] [lessons/catalog-and-store.md](lessons/catalog-and-store.md) — Lesson catalog filtering on Home and per-lesson JSON storage with shared ordered IO.
  Keywords: catalog, lessons, filtering, home, storage, json, persistence, levels, categories, icons
- [~] [lessons/lesson-lifecycle.md](lessons/lesson-lifecycle.md) — Lesson opening, instruction reuse, resume with recap, Restart, Delete, and voice or text creation.
  Keywords: lifecycle, opening, instruction, resume, recap, restart, deletion, creation, voice, text

## level-check

- [~] [level-check/history-and-persistence.md](level-check/history-and-persistence.md) — Private JSON history records for graded level checks and their read-only local browser.
  Keywords: history, persistence, json, records, browser, storage, retry, identity, grading, read-only
- [~] [level-check/interview-and-grading.md](level-check/interview-and-grading.md) — Spoken CEFR placement interview without corrections, graded result, Apply/Keep choice, and focus lesson.
  Keywords: interview, grading, cefr, placement, weaknesses, strengths, focus-lesson, apply, evaluation, questions

## prompting

- [~] [prompting/system-instruction.md](prompting/system-instruction.md) — Assembly of Live tutor system instruction from template assets, lesson instruction, and recap.
  Keywords: system-instruction, templates, assembly, placeholders, tutor-base, lesson-instruction, recap, kickoff, native-language, level
- [X] [prompting/text-model.md](prompting/text-model.md) — REST text-model preparation of lesson instructions and generation of progress recaps.
  Keywords: text-model, rest, preparation, recap, topic-preparation, structured-json, gemini, timeout, cancellation, prompts

## review

- [~] [review/saved-mistakes.md](review/saved-mistakes.md) — Automatic model-selected saving of accepted corrections, recurrence across reviews, and independent deletion.
  Keywords: saved-mistakes, corrections, recurrence, equivalence, deletion, storage, reviews, identity, aggregation, browsing
- [~] [review/selected-mistake-practice.md](review/selected-mistake-practice.md) — Ephemeral targeted voice practice on one to five selected saved correction pairs.
  Keywords: practice, selected-mistakes, voice, drill, pairs, ephemeral, instruction, live-session, selection, repetition
- [~] [review/session-review.md](review/session-review.md) — Automatic evidence-checked session review at End with citation filtering and a next practice goal.
  Keywords: session-review, evidence, citations, corrections, feedback, end, goal, persistence, retry, browsing
