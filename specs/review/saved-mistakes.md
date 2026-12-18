# Saved Mistakes

WHAT: Every citation-checked correction from a finished automatic session review is saved
automatically to My mistakes, aggregated across distinct reviews by equivalent pair.
HOW: After the review record is saved, each accepted correction is merged into a separate
private pair-derived JSON record holding first-saved wording and distinct source review ids;
recurrence is that id count. Pairs are browsable and independently deletable, and 1–5 can be
selected for voice practice.

## Scope

In scope: automatic model-selected collection, pair identity/equivalence, distinct-review
recurrence, independent private storage, My mistakes browsing and deletion. Review
generation and citations are in [session-review.md](session-review.md); drills are in
[selected-mistake-practice.md](selected-mistake-practice.md).

Excluded: manual Save/selection (superseded, not implemented), semantic-equivalence grouping,
counting repetitions or drill attempts, modifying source reviews or lessons, migration of
reviews saved before automatic collection (their unselected corrections stay out).

## Requirements

### [X] Automatic collection of accepted corrections after review save

- Review prompt asks model to list only corrections worth keeping; every accepted
  (citation-checked) correction of the finished review is saved automatically — no manual
  Save action. Review with no corrections saves no mistakes.
- Order: review record is saved first, then each correction, inside the same storage-retry
  step. Rationale (non-obvious): a mistake never cites an unsaved source review; re-running
  after any failure is safe because review re-save replaces by identity and duplicate
  sources do not increase recurrence.
- End screen reports how many corrections were saved. Reopened reviews are read-only.
- Sources: app/src/main/java/com/flux/englishtutor/review/ReviewGeneration.kt,
  app/src/main/java/com/flux/englishtutor/review/MistakeStore.kt,
  app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt,
  app/src/main/assets/prompts/session_review.md,
  app/src/test/java/com/flux/englishtutor/review/ReviewGenerationTest.kt,
  app/src/test/java/com/flux/englishtutor/review/MistakeStoreTest.kt

### [X] Pair identity, equivalence and distinct-review recurrence

- Identity: SHA-256 of JSON `[normalizedOriginal, normalizedCorrected]`; filename is that
  hex id, so no separate mutable index exists.
- Normalization: Unicode whitespace runs collapse to one space, trimmed, lowercased with
  root locale. Case/whitespace differences are ignored; punctuation and different corrected
  forms remain distinct entries. Equivalence is textual only, not semantic.
- Entry keeps first-saved original/corrected wording and the list of distinct source review
  ids. Recurrence = number of distinct source reviews — not repetitions within one review,
  not retries, not drill attempts. Duplicate source (including same pair twice in one
  review) is a non-mutating success.
- Save validates: review id nonblank, correction belongs to that review's accepted
  corrections, and correction is still supported by review source evidence.
- Sources: app/src/main/java/com/flux/englishtutor/review/SavedMistake.kt,
  app/src/main/java/com/flux/englishtutor/review/MistakeStore.kt,
  app/src/main/java/com/flux/englishtutor/review/SessionReview.kt,
  app/src/test/java/com/flux/englishtutor/review/SavedMistakeTest.kt,
  app/src/test/java/com/flux/englishtutor/review/MistakeStoreTest.kt

### [X] Independent private storage with damaged-file preservation

- One record per pair in private `mistakes/<id>.json`: original, corrected, sourceReviewIds.
  Shared mutex across store instances serializes read/merge/write; temporary-file/rename
  saves; concurrent instances lose no distinct sources.
- Stored records validate on read: nonblank pair, nonempty distinct source ids, filename
  equals computed pair id.
- Unreadable/damaged entries are preserved and reported (warning beside valid entries),
  never overwritten as a new empty record by a save; read/save failures are visible and
  retryable. Directory-read failure offers Retry.
- Saving/deleting a mistake never modifies its source review or lesson files; existing
  review/lesson formats unchanged.
- Sources: app/src/main/java/com/flux/englishtutor/review/MistakeStore.kt,
  app/src/main/java/com/flux/englishtutor/review/SavedMistake.kt,
  app/src/test/java/com/flux/englishtutor/review/MistakeStoreTest.kt

### [X] My mistakes browsing and independent deletion

- Home opens My mistakes locally: no API key or microphone needed to browse. List sorted by
  recurrence descending, then pair id; stacked You said / Tutor's correction pairs with
  Occurrences count; loading, empty-state and retryable error/warning states.
- Delete removes only that pair's file; source review and lesson unchanged. Invalid id
  rejected. Failed delete retains card and action for retry. A deleted pair is re-added
  only when a later new review cites it again (no Save from reopened reviews).
- Selecting a pair for practice is handled in selected-mistake-practice.md; deleting a
  selected pair removes its selection only after successful deletion.
- Sources: app/src/main/java/com/flux/englishtutor/ui/MistakesScreen.kt,
  app/src/main/java/com/flux/englishtutor/review/MistakeStore.kt,
  app/src/main/java/com/flux/englishtutor/ui/HomeScreen.kt,
  app/src/main/java/com/flux/englishtutor/MainActivity.kt,
  app/src/test/java/com/flux/englishtutor/review/MistakeStoreTest.kt

### [X] Automatic-save wording in UI copy and code comments

Description: My mistakes header describes corrections saved automatically at the end of
sessions; its empty state says corrections worth keeping are saved automatically when a
session ends. SavedMistake/MistakeStore header comments describe automatic saving from
session reviews. No manual Save action exists in the automatic flow.
Acceptance: UI copy and comments describe automatic saving at End/session review; no
instruction directs user to press Save in a review; behavior unchanged.
Sources: app/src/main/java/com/flux/englishtutor/ui/MistakesScreen.kt,
app/src/main/java/com/flux/englishtutor/review/SavedMistake.kt,
app/src/main/java/com/flux/englishtutor/review/MistakeStore.kt

### [P] On-device presentation verification pending

Reason: automated checks cover storage, recurrence and screen state logic; actual device
layout and real-use presentation of My mistakes remain unverified pending on-device check.
