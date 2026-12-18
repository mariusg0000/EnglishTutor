# Settings and API key storage

WHAT: User settings for the tutor: CEFR level, native language, tutor voice,
speaking speed, Live and text model IDs, and the Gemini API key held encrypted
on-device, with a settings form whose save must succeed before navigation.
HOW: `AppSettings` is a data class with constants for defaults and allowed
values. `SettingsRepository` persists it in Preferences DataStore as a Flow;
the API key is stored only as `ApiKeyCipher` AES-256-GCM ciphertext under an
Android Keystore key. `SettingsViewModel` delegates saves to `SettingsSaver`,
which reports progress and recoverable failures and only then permits the
caller to navigate. `SettingsScreen` edits the values with plain `remember`
form state.

## Scope

In scope: settings values, defaults and limits; encrypted key storage and its
undecryptable fallback; DataStore persistence; the settings form controls and
their save normalization; save-state gating of navigation and retry.

Out of scope (consumers in other modules): applying the speaking speed or
voice to a session, using native language in prompts/translations, calling the
Live or text models, and gating session start on a stored key outside the
mistake-practice wiring in the shell. Backup prohibition is in scope only
because the device-bound key forces it.

## Requirements

### [X] Settings model defaults and allowed values

Defaults: level `B1` from allowed levels A1, A2, B1, B2, C1, C2; native
language `Romanian`; voice `Kore` from the 30 prebuilt voice names in
`AppSettings.VOICES`; Live model `gemini-3.8-live`; text model
`gemini-3.5-flash-lite`; speaking speed 0.85. Speaking-speed limits are
0.70 minimum and 1.00 maximum. `hasApiKey` is true exactly when the in-memory
API key is non-blank; the key is held decrypted only in memory.

Sources: app/src/main/java/com/flux/englishtutor/settings/AppSettings.kt (AppSettings, LEVELS, VOICES, hasApiKey)

### [X] Speaking speed snaps to 0.05 steps inside its range

`roundSpeed` snaps a value to the nearest 0.05 step (value × 20 rounded, then
divided by 20) and coerces the result into 0.70–1.00 inclusive. Unit tests
cover the default 0.85, snapping (0.8499 and 0.87 to 0.85, 0.88 to 0.90) and
clamping at both bounds.

Sources: app/src/main/java/com/flux/englishtutor/settings/AppSettings.kt (roundSpeed, MIN_SPEAKING_SPEED, MAX_SPEAKING_SPEED), app/src/test/java/com/flux/englishtutor/settings/AppSettingsTest.kt

### [X] Settings form fields and controls

The form shows: a Gemini API key field masked by password visual
transformation with a show/hide toggle, password keyboard with autocorrect
disabled, and supporting text stating it is stored encrypted on this device; a
single-choice segmented level control over A1–C2; a single-line free-text
native language field; a tutor voice dropdown button opening a menu of all 30
voices; a speaking-speed slider over 0.70–1.00 with 5 steps whose current
value is shown formatted to two decimals with a multiplication sign, plus the
note that it applies from the next session; and two single-line model fields
labelled for the Conversation (Live API) and Text tasks. The content scrolls
and applies IME padding. All controls are disabled while a save is in flight.

Sources: app/src/main/java/com/flux/englishtutor/ui/SettingsScreen.kt (SettingsScreen, VoicePicker)

### [X] Form state is ephemeral so the plaintext key never enters saved instance state

Every form field, including the API key and its visibility flag, uses
`remember` seeded from the initial settings; nothing in the form uses
`rememberSaveable`. Recreating the screen reseeds the fields from the current
settings.

Rationale: the plaintext key must never be written to the saved-instance-state
bundle.

Sources: app/src/main/java/com/flux/englishtutor/ui/SettingsScreen.kt (SettingsScreen form state)

### [X] Save normalization: trimmed fields, empty text fields fall back to defaults, blank key removes the key

On save the screen trims the API key, native language and both model IDs;
empty native language saves as `Romanian` and empty model fields save as their
defaults, while level, voice and speaking speed save as selected. In the
repository a blank key removes the stored `api_key_encrypted` preference, and
a non-blank key replaces it with fresh ciphertext; level, native language,
voice, live model, text model and speaking speed are written to their
DataStore keys under the `settings` preferences store.

Sources: app/src/main/java/com/flux/englishtutor/ui/SettingsScreen.kt (onSave AppSettings construction), app/src/main/java/com/flux/englishtutor/settings/SettingsRepository.kt (save, preferencesDataStore settings)

### [X] API key encrypted with an Android Keystore AES-256-GCM key, ciphertext only in DataStore

Encryption uses `AES/GCM/NoPadding` with a 256-bit AES key generated inside
Android Keystore under alias `gemini_api_key` (the key itself never leaves the
Keystore), a 12-byte IV and a 128-bit GCM tag; the stored form is Base64
without wrapping of IV concatenated with ciphertext-plus-tag. Only this
ciphertext is persisted; decryption happens when settings are read and the
plaintext exists only in memory. The settings, settings-screen, theme and
shell code paths contain no logging calls recording the key.

Rationale: there is no backend proxy, so the paid-capable account key stays on
the device in encrypted form.

Sources: app/src/main/java/com/flux/englishtutor/settings/ApiKeyCipher.kt (encrypt, decrypt, secretKey), app/src/main/java/com/flux/englishtutor/settings/SettingsRepository.kt

### [X] Undecryptable stored key reads as no key

When settings are read, a stored ciphertext that fails Base64 decoding or
decryption (for example after the Keystore key is lost) is caught and yields
an empty API key, so the app presents the no-key state instead of failing.

Sources: app/src/main/java/com/flux/englishtutor/settings/SettingsRepository.kt (settings Flow mapping), app/src/main/java/com/flux/englishtutor/settings/AppSettings.kt (hasApiKey)

### [X] Backup and device transfer disabled because the key is device-bound

The manifest sets `allowBackup=false` and references data-extraction rules
that exclude every domain (root, file, database, sharedpref, external) from
both cloud backup and device transfer, because the ciphertext cannot be
decrypted under another device's Keystore key.

Sources: app/src/main/AndroidManifest.xml, app/src/main/res/xml/data_extraction_rules.xml

### [X] Only a successful save permits navigation; recoverable failures stay visible and retryable

`SettingsSaver` returns true only after the persist operation succeeds, and
`SettingsViewModel.save` invokes its `onSaved` callback only on true. A second
submission while one is in flight is ignored without persisting again.
`IOException`, `GeneralSecurityException` and `ProviderException` are caught,
surfaced as an error message prefixed "Could not save settings. Try Save
again:", and leave `saving` false so Save can be retried; a successful retry
clears the error. Any other exception, including cancellation, propagates
without setting an error or permitting navigation. Unit tests cover success,
IO failure, Keystore failure, retry clearing, cancellation propagation and
concurrent-submission suppression.

Sources: app/src/main/java/com/flux/englishtutor/settings/SettingsSaver.kt (SettingsSaver, SettingsSaveState), app/src/main/java/com/flux/englishtutor/settings/SettingsViewModel.kt (save, saveState), app/src/test/java/com/flux/englishtutor/settings/SettingsSaverTest.kt

### [X] Settings screen stays put while saving; back discards only when not saving

While saving, the Settings screen disables its fields, back button and Save
button (labelled "Saving…") and shows the current save error above the form.
The shell's Settings back handler and back callback return Home only when no
save is in flight, discarding edits; the save callback navigates Home only
through the success callback above. Applying an assessed level from elsewhere
uses the same save-then-leave contract.

Sources: app/src/main/java/com/flux/englishtutor/ui/SettingsScreen.kt (SettingsScreen saving and errorMessage parameters), app/src/main/java/com/flux/englishtutor/MainActivity.kt (Screen.Settings branch, Screen.Conversation onApplyLevel)
