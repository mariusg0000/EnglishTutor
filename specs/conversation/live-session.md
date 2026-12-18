# Live session

WHAT: One live voice session with the Gemini Live API at a time: setup, microphone capture, tutor playback, session states, mute, reconnection, and on-screen transcript. Speaking over the tutor interrupts playback (barge-in).
HOW: Activity-scoped `ConversationViewModel` owns the session and survives configuration changes. `LiveProtocol` builds/parses the JSON wire format, `LiveClient` runs one OkHttp WebSocket connection, `AudioCapture`/`AudioPlayer` each run on their own thread, `ConversationScreen` renders state. Server callbacks are posted to the main thread; events from a replaced connection are ignored; the capture thread reads only the volatile ready client.

## Scope

In scope: session lifecycle and setup, Start/Resume kickoff, audio loop (16 kHz in, 24 kHz out, time-stretch speed), communication-mode routing, audio focus, barge-in, mute, resumption with sliding-window compression, reconnection/backoff/quota/fresh-session fallback, live transcript display and turn-save routing, `create_lesson`/`finish_level_check` tool calls only as session routing, End routing as the review trigger.

Out of scope: lesson preparation, persistence and recap production (lessons specs); prompt wording (prompting specs, except [correction-cycle.md](correction-cycle.md) for prompt-level teaching behavior routed through a lesson session); review generation and mistake storage (review specs); level assessment (level-check specs); settings storage (app specs); selected-mistake practice content (review specs).

## Requirements

### [X] Session setup message

`LiveClient` opens `wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent` and appends `?key=<API_KEY>`; the key travels only in that URL query, is never logged, and is masked (`***`) in connection-failure messages shown to the user. The setup sent on open contains: `models/<live model>`, response modality `AUDIO` only, prebuilt voice from Settings (default `Kore`), the assembled system instruction, empty `inputAudioTranscription` and `outputAudioTranscription`, `contextWindowCompression.slidingWindow`, and `sessionResumption` (with `handle` only when a resumption handle is stored). A tool declaration is added only for the session modes below. Audio and key are not logged or stored by the app.

Sources: app/src/main/java/com/flux/englishtutor/live/LiveProtocol.kt, app/src/main/java/com/flux/englishtutor/live/LiveClient.kt, app/src/main/java/com/flux/englishtutor/settings/AppSettings.kt, app/src/test/java/com/flux/englishtutor/live/LiveProtocolTest.kt

### [X] Session modes routed through one session path

Modes are exclusive and share the ordinary audio/Live path: regular lesson, new-lesson discovery, level check, selected-mistake practice. Setup declares `create_lesson(topic, details?)` only in the new-lesson session and `finish_level_check()` (no parameters) only in the level check; other modes declare no tools. The level check plays tutor audio at speed 1.0 regardless of Settings; other modes use the Settings speaking speed. Preparation failure (`IOException`) ends the session with an error before any audio starts; audio-focus grant is requested before connecting, and denial ends the session with "Audio is in use by another app." `start()` is a no-op unless the session is idle.

Sources: app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt, app/src/main/java/com/flux/englishtutor/live/LiveProtocol.kt

### [X] Start/Resume kickoff on fresh connections

After `setupComplete`, a fresh connection (no stored handle) first receives `realtimeInput.text`: `Resume` when the lesson has a recap, otherwise `Start`. A resumed connection (handle present) receives nothing extra. This includes the fresh fallback after a rejected handle. The kickoff is deferred while audio focus is lost and is sent when focus returns, so a fresh session does not speak its opening while another app holds audio.

Sources: app/src/main/java/com/flux/englishtutor/live/LiveProtocol.kt, app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt, app/src/test/java/com/flux/englishtutor/live/LiveProtocolTest.kt

### [X] Audio capture and upload

Microphone capture starts once, after the first successful setup. Capture uses `AudioRecord` with source `VOICE_COMMUNICATION`, PCM 16-bit mono 16 kHz, in 40 ms chunks (1280 bytes), with platform echo canceler and noise suppressor enabled when available. Chunks are sent as `realtimeInput.audio` with mime type `audio/pcm;rate=16000` (base64), only while the connection is ready, the session is not muted or focus-paused, and the status is not Preparing or Evaluating. Raw audio is never logged or stored.

Sources: app/src/main/java/com/flux/englishtutor/audio/AudioCapture.kt, app/src/main/java/com/flux/englishtutor/live/LiveProtocol.kt, app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt

### [X] Audio playback and barge-in

Tutor audio (`serverContent.modelTurn` inline data, PCM 16-bit mono 24 kHz) is queued in arrival order and streamed to `AudioTrack` in 20 ms slices, usage `USAGE_VOICE_COMMUNICATION`. On `serverContent.interrupted`, playback stops at once: the queue is cleared, the buffered track audio is flushed, and the current chunk is abandoned (barge-in). The transcript text already received is kept. The "speaking" estimate is the enqueued audio duration divided by the playback speed, compared against elapsed realtime.

Sources: app/src/main/java/com/flux/englishtutor/audio/AudioPlayer.kt, app/src/main/java/com/flux/englishtutor/live/LiveProtocol.kt, app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt

### [X] Speaking speed (time-stretch, pitch unchanged)

Each session's player fixes its speed at session start: the Settings speaking speed (range 0.70×–1.00× in 0.05 steps, default 0.85×) via `AudioTrack` playback parameters with pitch held at 1.0, so the voice is time-stretched rather than lowered. A Settings change applies from the next session. The level check is the exception: it always plays at 1.0. Barge-in stops playback at any speed. The complementary calm-pace prompt wording lives in the prompting specs.

Sources: app/src/main/java/com/flux/englishtutor/audio/AudioPlayer.kt, app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt, app/src/main/java/com/flux/englishtutor/settings/AppSettings.kt

### [X] Communication-mode audio routing

The session sets `MODE_IN_COMMUNICATION` for its duration, giving the platform echo canceler the playback reference. Routing is chosen once at session start: on API 31+ a connected headset (wired, USB, Bluetooth SCO, BLE) is selected explicitly via `setCommunicationDevice`, otherwise the built-in speaker; on API 29–30 Bluetooth SCO is started when present (wired headsets keep the default route), otherwise the speakerphone is on when no headset type is connected. A headset connected or disconnected mid-session takes effect next session. Routing and mode are restored when the session ends.

Sources: app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt

### [X] Audio focus pause and resume

Focus is requested as `AUDIOFOCUS_GAIN` with voice-communication attributes. Permanent or transient focus loss pauses the session: playback is interrupted (queue and track buffer dropped), no microphone audio is sent, incoming tutor audio is discarded, and `audioStreamEnd` is sent to the ready connection. Regaining focus resumes sending and, for a fresh session, releases the deferred Start/Resume. Focus loss/gain is tracked independently while connecting, reconnecting, preparing, or evaluating: those work states stay visible, and a setup completing while focus is still lost enters Paused.

Sources: app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt, app/src/main/java/com/flux/englishtutor/ui/ConversationScreen.kt, app/src/test/java/com/flux/englishtutor/conversation/AudioFocusTest.kt

### [X] Mute

Mute stops microphone upload (capture chunks are gated, not sent) and sends `realtimeInput.audioStreamEnd` on the ready connection so the server does not wait for speech. Unmute sends no explicit message; upload resumes with the next chunk. The Mute button is disabled while idle, preparing, connecting, or evaluating.

Sources: app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt, app/src/main/java/com/flux/englishtutor/live/LiveProtocol.kt, app/src/main/java/com/flux/englishtutor/ui/ConversationScreen.kt

### [X] Resumption handle and sliding-window compression

Every setup enables sliding-window compression and session resumption. Only a `sessionResumptionUpdate` with `resumable: true` and a non-empty `newHandle` is stored (latest wins, in memory for the session); later setups include that handle, and a resumed connection keeps the conversation context.

Limit, contrary to earlier "without a time limit" / "unlimited session length" claims: the code does not make a session unlimited. Each WebSocket connection is replaced on `goAway` (about 10 minutes per connection), and a session receiving no audio input (e.g. long mute) expires on the server after about 8 minutes — compression makes no difference there — after which the session continues fresh without its earlier context. Handle validity duration is server-side and not established by the code.

Sources: app/src/main/java/com/flux/englishtutor/live/LiveProtocol.kt, app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt, app/src/test/java/com/flux/englishtutor/live/LiveProtocolTest.kt

### [X] Connection swap on goAway

On `goAway`, the session swaps to a new connection resumed from the stored handle. If a tutor turn is being generated (audio received, no `turnComplete`/`interrupted` yet), the swap waits for that `turnComplete`; otherwise it happens at once. During the swap, playback and capture keep running (already-received tutor audio plays to the end), but microphone audio is sent only once the new setup completes. Events and close callbacks from a replaced connection are ignored.

Sources: app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt, app/src/main/java/com/flux/englishtutor/live/LiveProtocol.kt

### [X] Drops: backoff retry, fresh fallback, quota end

WebSocket pings every 20 s detect a dead network. A failure before the first successful setup ends the session with the error (configuration-class failure, no retry). After a first successful setup, an unexpected close/failure retries with delays 0, 1, 2, 4, 8, 16, 30, 30 s (eight retries), resetting after each successful setup; when they run out the session ends with the last error. If the server rejects the handle (close reason containing "already connected", "not found", or "expired") while a handle is stored, the session restarts at once without a handle and without earlier context, including a fresh Start/Resume. Quota exhaustion — HTTP 429, or a close reason containing `RESOURCE_EXHAUSTED` or "quota" (case-insensitive) — ends the session at once with "The Gemini API quota is exhausted. Try again later." and is not retried.

Sources: app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt, app/src/main/java/com/flux/englishtutor/live/LiveClient.kt, app/src/main/java/com/flux/englishtutor/live/LiveProtocol.kt, app/src/test/java/com/flux/englishtutor/live/LiveProtocolTest.kt

### [X] Session states, timer, and screen lifecycle

Statuses: Idle, Preparing, Connecting, Listening, Speaking, Paused, Reconnecting, Evaluating, Evaluated, Ended, Error. Speaking is derived from the playback estimate (Listening↔Speaking only). The elapsed timer starts at the first successful setup and renders `mm:ss`, or `h:mm:ss` from one hour. The screen keeps the display on while shown, starts the session on entry, and stops it on background (unless the activity is changing configuration); a configuration change keeps the session and its state. The voice orb is decorative (not driven by audio level); Mute and End stay at the bottom. The transcript remains readable on the error state.

Sources: app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt, app/src/main/java/com/flux/englishtutor/ui/ConversationScreen.kt

### [X] Live transcript display

The screen shows only the current session's turns (`TranscriptTurn`: learner and tutor text), updated live on every transcription chunk; the last turn stays open until `turnComplete`, so a learner transcription arriving after the tutor started stays in its own turn. Earlier sessions, the Start/Resume kickoff, and the recap are not shown. Tutor messages appear on the left, learner on the right; an interrupted tutor reply keeps the text it reached. The list follows the latest message while scrolled to the end; scrolling away stops following, stopping at the end resumes it, and while not following a "Scroll to latest" button jumps to the end and resumes following. An empty transcript shows a placeholder text.

Sources: app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt, app/src/main/java/com/flux/englishtutor/ui/ConversationScreen.kt, app/src/test/java/com/flux/englishtutor/conversation/TranscriptTest.kt

### [X] Turn persistence routing

On `turnComplete`, the finished turn (input/output transcription concatenated per turn) is appended to the lesson's transcript and saved asynchronously. A failed save shows a recoverable warning without ending audio; the next completed turn saves the cumulative transcript and clears the warning on success. Level-check turns are kept in memory only (grading input, level-check specs). Sessions without a lesson (new-lesson discovery detail, mistake practice) write no lesson transcript. Lesson storage itself is specified in the lessons specs.

Sources: app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt, app/src/main/java/com/flux/englishtutor/live/LiveProtocol.kt

### [X] Tool-call session routing

`toolCall` parsing accepts `create_lesson` only with a call id and a non-blank topic (topic/details trimmed, blank details become null, values kept in the learner's own words untranslated) and `finish_level_check` with or without args; unknown functions and blank-topic calls are ignored. Routing is mode-gated in the session: `create_lesson` is acted on only in the new-lesson session — the microphone is held (Preparing) while the requested lesson is prepared and saved, then the session switches to that lesson as a fresh session; on preparation failure the error is returned to the tutor as a tool response, the error is shown, and the new-lesson session continues. `finish_level_check` is acted on only in a level check — remaining tutor audio plays out with the microphone held, then the session closes for grading. Creation and grading contracts live in the lessons and level-check specs.

Sources: app/src/main/java/com/flux/englishtutor/live/LiveProtocol.kt, app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt, app/src/test/java/com/flux/englishtutor/live/LiveProtocolTest.kt

### [X] End routing (review trigger)

Explicit End on a regular lesson snapshots the current session's visible transcript — including the still-open last turn, excluding recap and earlier sessions — before audio is released, and starts the automatic session review (review specs). Back/background leaves without generating a review, and mistake-practice End likewise leaves with no review and no lesson writes. Checks and topic-selection (new-lesson) sessions, and sessions without a lesson, never produce a review source; level-check End routing is specified in the level-check specs.

Sources: app/src/main/java/com/flux/englishtutor/conversation/ConversationViewModel.kt, app/src/main/java/com/flux/englishtutor/ui/ConversationScreen.kt, app/src/test/java/com/flux/englishtutor/conversation/SessionReviewEndTest.kt

### [ ] Long-session rollover verified on device

Description: Verify a session longer than 20 minutes with the microphone on continues without user action across at least one `goAway` connection rollover. Status so far: the rollover path is implemented, but the over-20-minute acceptance run (and any observed `goAway` rollover with continuous audio input) is still open.
Acceptance: On a phone, a >20-minute session with continuous audio input survives a `goAway` swap with context intact and no user action; result recorded with date and outcome.

### [P] Silence keepalive while muted

Deferred: sending silence while muted would keep the session alive past the ~8-minute no-input expiry, but costs input tokens. No decision taken; mute keeps sending nothing (see Mute).

### [P] Context restore after fresh fallback

Deferred: restoring earlier context into a fresh session (e.g. from the local transcript) after a rejected/expired handle was discussed and deferred. Current behavior: fresh session without earlier context.
