# Level Check History and Persistence

WHAT: Each graded level check is saved as one private JSON history record, and the learner can browse those records locally, read-only, without an API key or microphone permission.
HOW: `LevelCheckStore` writes each record to a temporary file and renames it into `files/level_checks/`; `LevelCheckEvaluation` retains a successful grade and its identity across retries so unfinished saves resume without re-grading. The history browser reads the existing JSON format read-only, newest first, preserving and reporting damaged files without rewriting them.

## Scope

In scope: the history JSON format and its strict decoding, atomic single-file saves, retry identity across the history/focus saves, and the read-only local history browser (list, detail, empty and damaged states).

Cross-references: the interview, grading and result presentation are shared with [Interview and Grading](interview-and-grading.md); Settings level belongs to [Settings](../app/settings.md) and theme to [Brand theme and icon](../app/brand-theme-icon.md); the focus lesson saved beside the history record belongs to [Lesson lifecycle](../lessons/lesson-lifecycle.md).

The earlier write-only history limitation is superseded by the browser below; the saved format is unchanged.

## Requirements

### [X] History record JSON format

- One record per evaluated check holds exactly: `time` (epoch milliseconds of grading; also the file name stem), `levelBefore` (level in Settings before the check), `level` (assessed), `summary`, `strengths`, `weaknesses`, `focusTitle`, `focusRequest`, and `transcript`.
- Decoding preserves stored text and transcript exactly (no trimming) and round-trips the writer's format, including legacy records with empty evidence lists.
- Decoding rejects, rather than defaulting or inventing data: missing fields, malformed JSON or wrong shapes/types, `time` that is not an integer (for example a string or fractional number), non-string or mixed-type list items, non-string `transcript`, levels outside A1–C2 (for example "B1+" or "unknown"), and blank `summary`, `focusTitle` or `focusRequest`.
- Sources: `app/src/main/java/com/flux/englishtutor/levelcheck/LevelCheck.kt`, `app/src/main/java/com/flux/englishtutor/prompt/TopicProtocol.kt`, `app/src/test/java/com/flux/englishtutor/levelcheck/LevelCheckJsonTest.kt`
- Rationale: a damaged past assessment must be reported, not silently reinterpreted with supplied defaults.

### [X] History store save

- Saving writes `<time>.json` in the app-private `level_checks/` directory: the JSON is written to `<time>.json.tmp` and renamed into place, so a reader never sees a half-written record; all file IO runs on the IO dispatcher.
- A failed write or rename throws `IOException` and leaves the record unsaved (a leftover `.tmp` file may remain). Later browsing ignores `.tmp` files and preserves them.
- Sources: `app/src/main/java/com/flux/englishtutor/levelcheck/LevelCheckStore.kt`, `app/src/test/java/com/flux/englishtutor/levelcheck/LevelCheckStoreTest.kt`

### [X] Evaluation identity and retry of unfinished saves

- One evaluation run grades (creating the record with the grading time and the level in Settings as `levelBefore`), then saves history, then saves the focus lesson, in that order.
- A successful grade is retained with its record identity for the current check: if the history save fails, the focus save is not attempted early, and retry does not re-grade; if only the focus save fails, retry does not repeat the completed history save or create a new identity. A failed grade itself may be requested again.
- The retained state is in memory only and is reset when the check is discarded or a new check starts.
- The history/focus pair is not atomic: leaving after a partial save can leave a history record without its focus lesson, and the history browser does not recreate missing focus lessons. Across retries within the current check, identity is preserved; there is no database or durable transaction for these two private JSON files, and existing file formats are unchanged.
- Sources: `app/src/main/java/com/flux/englishtutor/levelcheck/LevelCheckEvaluation.kt`, `app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt`, `app/src/test/java/com/flux/englishtutor/levelcheck/LevelCheckEvaluationTest.kt`
- Rationale: when the focus write failed, the learner needed a storage retry, not another assessment or an additional history record; keeping state within the current check prevents duplicate grading and history during Retry without a database or a data transition.

### [X] History browser list

- Home exposes "Level history", opening the browser without an API key or microphone permission and without any model call, saving, or settings change.
- Records are listed newest first by stored evaluation time (not by file name), each showing its local date/time and "Assessed <level> · Previous <levelBefore>".
- While loading, a spinner is shown. List and detail carry the note: "Transcript-based estimates, not pronunciation scores or certified assessments."
- Sources: `app/src/main/java/com/flux/englishtutor/ui/LevelHistoryScreen.kt`, `app/src/main/java/com/flux/englishtutor/ui/HomeScreen.kt`, `app/src/main/java/com/flux/englishtutor/MainActivity.kt`, `app/src/main/java/com/flux/englishtutor/levelcheck/LevelCheckStore.kt`

### [X] History browser detail is read-only

- Selecting a record shows its summary, strengths, weaknesses and focus title via the shared result presentation, marking the stored level before the check ("Level before check"), not today's Settings level. The focus card is informational with a neutral label and does not claim the lesson still exists or open anything.
- Opening a past result cannot apply a level, create a focus lesson, call either model, or save anything. Back from a record returns to the list, then to Home; the selection (by record time) survives configuration changes.
- Sources: `app/src/main/java/com/flux/englishtutor/ui/LevelHistoryScreen.kt`, `app/src/main/java/com/flux/englishtutor/ui/ConversationScreen.kt`

### [X] Empty, damaged and failed history handling

- A missing history directory or an empty directory is a clean empty history: browsing does not create the directory, and the empty state reads "No level checks yet. Use Check my level on Home to start a spoken check."
- A directory that cannot be listed throws instead of looking empty; the browser shows the failure with Retry, and Retry re-reads (succeeding once the directory problem is fixed).
- Unreadable, damaged or incomplete `.json` records are preserved untouched and reported by file name in a warning alongside the valid records; if every record is damaged, the warning is shown instead of pretending the history is new. Browsing never repairs, rewrites or deletes saved data.
- Sources: `app/src/main/java/com/flux/englishtutor/levelcheck/LevelCheckStore.kt`, `app/src/main/java/com/flux/englishtutor/levelcheck/LevelCheck.kt`, `app/src/main/java/com/flux/englishtutor/ui/LevelHistoryScreen.kt`, `app/src/main/java/com/flux/englishtutor/MainActivity.kt`, `app/src/test/java/com/flux/englishtutor/levelcheck/LevelCheckStoreTest.kt`
- Conflict note: a clean empty state is shown only when there is no warning; with damaged records (even if none are valid) the warning and Retry are shown and the explanatory empty text is not.

### [P] Crash recovery and atomic history/focus transaction

- Reason: not in approved scope; the pair of small private JSON files is intentionally left non-atomic, with retry identity preserved only within the current check.

### [P] Device layout/audio acceptance for result and history presentation

- Reason: automatic checks do not establish device-level layout or audio acceptance; those checks remain deferred while no phone is attached (see [Brand theme and icon](../app/brand-theme-icon.md)).
