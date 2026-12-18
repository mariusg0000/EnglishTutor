# Lessons: catalog and store

WHAT: Practice is organized as lessons: a topic or role-play scenario from a predefined editable catalog, or a custom lesson created by voice, by text, or as a level-check focus lesson. Home lists lessons filtered by the level in Settings, with opened lessons always shown. Each opened lesson is one JSON file in app-private storage.
HOW: The catalog asset `lessons.json` holds id, title, English topic request, CEFR levels, category and icon per lesson. Saved lesson files hold progress only; catalog-only fields (`levels`, `category`, `icon`) are never written to them. All lesson-store instances share one process-wide mutex covering reads, saves and deletes, and writes go through a temporary file plus rename. Lesson opening, resume, recap and creation are in [lesson-lifecycle.md](lesson-lifecycle.md).

## Scope

In scope: catalog asset, per-level Home filtering, lesson cards, per-lesson JSON files, shared ordered IO, and reporting plus preserving unreadable files.
Out of scope: sync or backup beyond the platform default (postponed below).

## Requirements

### [X] Predefined catalog asset

Description: `assets/lessons.json` is a JSON array of 28 lessons, ordered from beginner to advanced topics. Each entry has a lowercase filename-safe `id`, a `title`, an English `request`, the CEFR `levels` it suits (8–18 lessons per level), a `category` (everyday, travel, services, work, discussion) and a distinct Material Symbols `icon` key. The 10 original lessons (free-talk, job-interview, client-call, project-presentation, campsite, hotel, restaurant, shopping, doctor, airport) keep their ids.
Sources: app/src/main/assets/lessons.json; app/src/main/java/com/flux/englishtutor/lesson/Lesson.kt; app/src/test/java/com/flux/englishtutor/lesson/LessonJsonTest.kt; app/src/test/java/com/flux/englishtutor/ui/LessonVisualsTest.kt
Rationale: One catalog with level ranges avoids duplicate lessons per level; topics fit several levels.

### [X] Home list filtered by Settings level

Description: Home lists catalog lessons in catalog order for the level in Settings. A saved file replaces its catalog entry in place and carries that entry's `category` and `icon`. A catalog lesson whose `levels` do not include the Settings level is hidden unless it is opened (`lastOpened` set); a restarted lesson is filtered again. Custom lessons (voice, text, level-check focus) are always shown, after catalog lessons, in id order. A saved non-custom lesson whose id is no longer in the catalog is not listed. The list reloads each time Home is shown and when the level changes.
Sources: app/src/main/java/com/flux/englishtutor/lesson/Lesson.kt; app/src/main/java/com/flux/englishtutor/lesson/LessonStore.kt; app/src/main/java/com/flux/englishtutor/ui/HomeScreen.kt; app/src/main/java/com/flux/englishtutor/MainActivity.kt; app/src/test/java/com/flux/englishtutor/lesson/LessonJsonTest.kt

### [X] Lesson cards: status, last practiced, tile

Description: Each card shows a 48 dp tile with the lesson's icon on its category tint (one tint pair per category, light and dark); a custom lesson has no category or icon and gets a shared icon in the primary container colors. The card shows the title and either "New" or "In progress · <time since last practiced>" ("just now", "N h ago", "yesterday", "N days ago", in English regardless of system locale).
Sources: app/src/main/java/com/flux/englishtutor/ui/HomeScreen.kt; app/src/main/java/com/flux/englishtutor/ui/LessonVisuals.kt; app/src/test/java/com/flux/englishtutor/ui/LastPracticedTest.kt; app/src/test/java/com/flux/englishtutor/ui/LessonVisualsTest.kt

### [X] One JSON file per opened lesson, atomic write

Description: A saved lesson is `files/lessons/<id>.json` (the unit-tested store directory is injected) holding `id`, `title`, `request`, `custom`, and optionally `instruction`, `instructionLevel`, `lastOpened` (epoch ms), `recap` and `transcript`. Absent recap and empty transcript are omitted on encode. Saves write `<id>.json.tmp` and rename it over `<id>.json`. JSON is built and parsed with the kotlinx.serialization element API; there is no serialization plugin.
Sources: app/src/main/java/com/flux/englishtutor/lesson/Lesson.kt; app/src/main/java/com/flux/englishtutor/lesson/LessonStore.kt; app/src/test/java/com/flux/englishtutor/lesson/LessonJsonTest.kt; app/src/test/java/com/flux/englishtutor/lesson/LessonStoreTest.kt
Rationale: One file per lesson, no database: the data is a few small records with no queries, and per-file atomic writes avoid partial lessons.

### [X] Shared ordered IO across store instances

Description: All `LessonStore` instances share one process-wide mutex covering listing, loading, saving and deleting, so Home and Conversation operations cannot overlap and a queued Restart or Delete takes effect only after earlier saves, including pending per-turn progress saves.
Sources: app/src/main/java/com/flux/englishtutor/lesson/LessonStore.kt; app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt; app/src/test/java/com/flux/englishtutor/lesson/LessonStoreTest.kt

### [X] Unreadable saved files reported and preserved

Description: In the Home listing, a damaged or unreadable saved file is preserved unmodified, its lesson is omitted (never replaced by a catalog default), the other lessons remain usable, and a warning naming the file is shown with a Reload lessons action. Loading such a lesson directly fails with an IO error instead of overwriting its progress. A catalog or lessons-directory read failure is an IO error shown on Home with Reload lessons. Existing lesson JSON format is unchanged by this handling.
Sources: app/src/main/java/com/flux/englishtutor/lesson/LessonStore.kt; app/src/main/java/com/flux/englishtutor/ui/HomeScreen.kt; app/src/main/java/com/flux/englishtutor/MainActivity.kt; app/src/test/java/com/flux/englishtutor/lesson/LessonStoreTest.kt

### [P] Sync or backup beyond the platform default

Reason: Excluded in the design scope; no lesson sync or backup code exists.
