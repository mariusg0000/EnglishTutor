package com.flux.englishtutor.settings

import kotlin.math.roundToInt

/**
 * WHAT: User-configurable settings. The API key is held decrypted only in memory.
 */
data class AppSettings(
    val apiKey: String = "",
    val level: String = DEFAULT_LEVEL,
    val nativeLanguage: String = DEFAULT_NATIVE_LANGUAGE,
    val voice: String = DEFAULT_VOICE,
    val liveModel: String = DEFAULT_LIVE_MODEL,
    val textModel: String = DEFAULT_TEXT_MODEL,
    /** Playback speed of the tutor's voice; applies from the next session. */
    val speakingSpeed: Float = DEFAULT_SPEAKING_SPEED,
) {
    val hasApiKey: Boolean get() = apiKey.isNotBlank()

    companion object {
        const val DEFAULT_LEVEL = "B1"
        const val DEFAULT_NATIVE_LANGUAGE = "Romanian"
        const val DEFAULT_VOICE = "Kore"
        const val DEFAULT_LIVE_MODEL = "gemini-3.8-live"
        const val DEFAULT_TEXT_MODEL = "gemini-3.5-flash-lite"
        const val DEFAULT_SPEAKING_SPEED = 0.85f
        const val MIN_SPEAKING_SPEED = 0.70f
        const val MAX_SPEAKING_SPEED = 1.00f

        val LEVELS = listOf("A1", "A2", "B1", "B2", "C1", "C2")

        /** Prebuilt Gemini voices (same set as Gemini speech generation). */
        val VOICES = listOf(
            "Achernar", "Achird", "Algenib", "Algieba", "Alnilam", "Aoede",
            "Autonoe", "Callirrhoe", "Charon", "Despina", "Enceladus", "Erinome",
            "Fenrir", "Gacrux", "Iapetus", "Kore", "Laomedeia", "Leda",
            "Orus", "Pulcherrima", "Puck", "Rasalgethi", "Sadachbia", "Sadaltager",
            "Schedar", "Sulafat", "Umbriel", "Vindemiatrix", "Zephyr", "Zubenelgenubi",
        )

        /** Snaps [value] to the 0.05 slider step, within [MIN_SPEAKING_SPEED]..[MAX_SPEAKING_SPEED]. */
        fun roundSpeed(value: Float): Float =
            ((value * 20).roundToInt() / 20f).coerceIn(MIN_SPEAKING_SPEED, MAX_SPEAKING_SPEED)
    }
}
