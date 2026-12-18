# EnglishTutor

A personal Android app for practising spoken English with a real-time voice tutor.

The tutor talks with you, teaches each important mistake (correct form, short explanation, repetition, then a check question), rephrases unnatural word order or phrasing for you to repeat, and then keeps the conversation going. It's built around lessons — topics and role-plays you can resume at any time.

> Status: in development (version 0.10.0). A personal learning project, not a published store app.

## Screenshots

<div align="center">
  <img src="docs/screenshots/home-lessons.jpg" alt="EnglishTutor Home screen with the lesson catalog, level check actions and a New lesson button" width="300">
  <img src="docs/screenshots/settings.jpg" alt="Settings screen with the encrypted Gemini API key field, English level, native language, tutor voice and speaking speed" width="300">
</div>

## Features

- **Live voice conversation** with the Gemini Live API over a direct WebSocket connection — microphone capture and playback, adjustable speaking speed, interruption (barge-in), mute, audio focus, session resumption and reconnection, and a live auto-scrolling transcript.
- **Correction cycle** for important mistakes: correct form, explanation, repetition and a check question. At A1–A2 a misunderstood explanation may be given once in your native language; the conversation itself stays in English.
- **Lesson catalog** of 28 lessons on Home, filtered by the CEFR level set in Settings (already-opened lessons always stay visible). Each lesson's instruction is prepared once per level and stored locally.
- **Create your own lessons** — by voice, using the `create_lesson` tool during conversation, or through a text form.
- **Resume anytime** — per-turn transcripts plus a recap of facts, progress and mistakes, written when a session ends.
- **Automatic session reviews** — at the end of a session, corrections are extracted with evidence checks (unsupported ones are dropped) and a next practice goal is suggested. Reviews are stored on-device and can be reopened from lesson menus.
- **My mistakes** — correction pairs worth keeping are saved automatically from reviews, with recurrence tracked across distinct sessions. You can delete pairs independently and drill 1–5 selected pairs in a focused voice practice session.
- **Level check** — a spoken CEFR placement interview with no corrections during the interview, graded afterwards, with Apply/Keep of the suggested level, a focus lesson for recurring weaknesses, and a local history browser.
- **Settings** for CEFR level, native language, voice, speaking speed and model IDs. Requests such as creating a lesson or translating a single expression may be made in your native language.

## How it works

- **Conversation:** Gemini Live API over WebSocket. PCM audio at 16 kHz in / 24 kHz out, played back time-stretched (pitch unchanged) at the speaking speed from Settings. Context compression and session resumption carry a session across connections.
- **Everything else:** a Gemini text model over REST prepares lesson instructions, writes the progress recaps used to resume a lesson, grades level checks and reviews finished sessions (structured JSON). Leaving a screen cancels pending requests.
- **Prompt assembly:** a base template plus the lesson's instruction and recap form the system instruction.
- **Local storage:** a catalog asset plus one JSON file per opened or created lesson; reviews, saved mistakes and level-check history are separate private JSON files on the device.
- **No backend.** The Gemini API key is entered in Settings and stored encrypted on the device (Android Keystore). Backup and device transfer are disabled because the key is bound to the device.

## Privacy notes

- Audio and conversation content are sent to the Google Gemini API to run the tutor.
- Lessons, reviews, mistakes and history stay in the app's private storage on your device.
- A local `.env` file with `gemini_api_key` may be used for shell-side API checks only. It is git-ignored and must never be committed.

## Tech stack

- Kotlin (JVM toolchain 17), Jetpack Compose with Material 3
- OkHttp (WebSocket client), kotlinx.serialization
- DataStore Preferences, AndroidX Lifecycle and Coroutines
- Minimum SDK 29 (Android 10), target/compile SDK 37

## Build

Prerequisites: JDK 17, Android SDK, and a Gemini API key (entered in the app's Settings after installing).

```bash
export JAVA_HOME="/path/to/jdk"
export ANDROID_HOME="/path/to/android-sdk"

./gradlew test
./gradlew assembleDebug
```

The debug APK is produced at `app/build/outputs/apk/debug/app-debug.apk`.

Replace the paths above with your local JDK and Android SDK installations.

## Project structure

- `app/src/main/java/com/flux.englishtutor/`
  - `settings/` — settings and the encrypted API key
  - `live/` — Live API wire format and WebSocket client
  - `audio/` — microphone capture and playback
  - `conversation/` — session view model (states, audio focus, routing)
  - `lesson/` — lesson model, catalog and local store
  - `levelcheck/` — level-check history records and their store
  - `review/` — session evidence/feedback, saved mistakes and selected practice
  - `prompt/` — prompt templates and text-model preparation
  - `ui/` — screens and theme
- `app/src/main/assets/` — prompt templates and the lesson catalog
- `specs/` — the written specification (implemented requirements marked `[X]`)

## License

Released under the MIT License — see [LICENSE](LICENSE).

The bundled Plus Jakarta Sans font is used under the SIL Open Font License; see `app/src/main/assets/licenses/plus_jakarta_sans_OFL.txt`.
