# App shell and navigation

WHAT: Single-activity Android shell for `com.flux.englishtutor`: launcher entry,
screen-state navigation between Home, Settings, Conversation, Level history,
Text lesson, Saved reviews and My mistakes, microphone-permission request
plumbing before session screens, and save-before-leave wiring.
HOW: `MainActivity` is a `ComponentActivity` that enables edge-to-edge and sets
Compose content with `EnglishTutorTheme` wrapping `EnglishTutorApp`. Navigation
is a `when` switch over a private `Screen` enum held in Compose state; there is
no navigation library dependency. The shell draws nothing until the settings
`StateFlow` emits its first value.

## Scope

In scope: activity/manifest entry, app name and window theme, the screen switch
and its saved state, session-open permission plumbing, callbacks routing to
module-specific screens, and stopping the conversation session when leaving it.

Out of scope (owned by other modules, cross-linked from the migration return):
Home/lesson list and lesson actions, Conversation session state/audio/orb,
Text lesson creation, Mistakes browsing and practice payload rules, Saved
reviews, Level history lists, and the permission-explanation UI shown by the
calling screen. Accounts, aggregate statistics and store publishing are not
part of this shell.

## Requirements

### [X] Single launcher activity with app name and bare window theme

One exported `MainActivity` with a MAIN/LAUNCHER intent filter,
`windowSoftInputMode=adjustResize` and `supportsRtl=true`. The application
label is `English Tutor`, the window theme is a `NoActionBar` Material theme,
and both `icon` and `roundIcon` point at the adaptive launcher icons. Declared
permissions are INTERNET, RECORD_AUDIO and MODIFY_AUDIO_SETTINGS. No service is
declared in the manifest.

Sources: app/src/main/java/com/flux/englishtutor/MainActivity.kt (MainActivity), app/src/main/AndroidManifest.xml, app/src/main/res/values/strings.xml (app_name), app/src/main/res/values/themes.xml (Theme.EnglishTutor)

### [X] Screen-state navigation without a navigation library

`EnglishTutorApp` switches on `Screen` with exactly seven destinations: Home,
Settings, Conversation, LevelHistory, TextLesson, SavedReviews, Mistakes. Each
branch composes the corresponding screen and wires its callbacks; no
navigation-component dependency exists in the app module dependencies, so
routes, arguments and back handling are the state variables and lambdas in
`MainActivity` (screen, lessonId, levelCheck, reviewLessonId,
practiceMistakes).

Sources: app/src/main/java/com/flux/englishtutor/MainActivity.kt (Screen, EnglishTutorApp), app/build.gradle.kts

### [X] Navigation parameters survive recreation, transient load state does not

The current screen, lesson id, level-check flag, saved-reviews lesson id,
microphone-denied flag and selected practice mistakes are `rememberSaveable`;
practice mistakes persist through a `listSaver` using MistakeJson encode/decode
without writing a practice record. Lesson/history/review listing versions,
loaded listings and load/action error messages are plain `remember` state and
reset when this composition is recreated.

Sources: app/src/main/java/com/flux/englishtutor/MainActivity.kt (EnglishTutorApp, practiceMistakes listSaver)

### [X] Nothing renders until first settings emission

`SettingsViewModel.settings` is a `StateFlow<AppSettings?>` starting at `null`
(shared with `WhileSubscribed(5000)`), and `EnglishTutorApp` returns early
while it is `null`. Screens therefore never compose with placeholder settings
values while DataStore has not emitted yet.

Sources: app/src/main/java/com/flux/englishtutor/MainActivity.kt (current settings gate), app/src/main/java/com/flux/englishtutor/settings/SettingsViewModel.kt (settings)

### [X] Microphone permission requested before opening a session screen

Opening a session (existing lesson, new voice lesson, level check, created
text lesson, mistake practice) goes through `openSession`: if RECORD_AUDIO is
granted the shell switches to Conversation, otherwise it launches the runtime
permission request. The result sets the saved denied flag passed to Home and
My mistakes, and a grant switches to Conversation; the learner's pending
lesson/level-check/practice parameters set by `openSession` are retained for
that switch. Mistake practice additionally requires a non-blank API key and
the practice-selection guard before `openSession` is called. The explanation
shown on denial is rendered by the calling module screen, not by the shell.

Sources: app/src/main/java/com/flux/englishtutor/MainActivity.kt (openSession, micPermission, micDenied), app/src/main/AndroidManifest.xml

### [X] Home callbacks route to module screens and session variants

From Home the shell wires: existing lesson and new voice lesson to a regular
session, level check to a session with the level-check flag, new lesson by
text to the TextLesson screen, level history and mistakes to their screens,
and a lesson's saved reviews to SavedReviews carrying that lesson id. After a
text lesson is created the shell returns via Home into that lesson's session.

Sources: app/src/main/java/com/flux/englishtutor/MainActivity.kt (Screen.Home branch, Screen.TextLesson branch)

### [X] Leaving Conversation stops the session before returning Home

The Conversation branch's leave lambda calls `conversation.stop()` and then
switches to Home; the system Back handler on that screen invokes the same
leave path. Applying an assessed level from Conversation saves through the
settings save path and leaves only on successful persistence (see the settings
spec).

Sources: app/src/main/java/com/flux/englishtutor/MainActivity.kt (Conversation branch, leave, onApplyLevel)
