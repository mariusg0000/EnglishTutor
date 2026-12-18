/*
 * Microphone capture for the live session: PCM 16-bit mono 16 kHz in 40 ms chunks.
 * HOW: Source VOICE_COMMUNICATION plus the platform echo canceler and noise suppressor when the
 * device has them, so the tutor's voice from the speaker is not sent back as user speech.
 * Raw audio is never logged or stored.
 */
package com.flux.englishtutor.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor

class AudioCapture(private val onChunk: (ByteArray) -> Unit) {

    @Volatile private var running = false
    private var thread: Thread? = null

    // RECORD_AUDIO is granted on Home before a session can start.
    @SuppressLint("MissingPermission")
    fun start() {
        val minBuffer = AudioRecord.getMinBufferSize(
            SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
        )
        val record = AudioRecord(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            maxOf(minBuffer, CHUNK_BYTES * 4),
        )
        val echoCanceler = if (AcousticEchoCanceler.isAvailable()) AcousticEchoCanceler.create(record.audioSessionId) else null
        val noiseSuppressor = if (NoiseSuppressor.isAvailable()) NoiseSuppressor.create(record.audioSessionId) else null
        echoCanceler?.enabled = true
        noiseSuppressor?.enabled = true
        running = true
        thread = Thread({
            record.startRecording()
            val buffer = ByteArray(CHUNK_BYTES)
            while (running) {
                val read = record.read(buffer, 0, buffer.size)
                if (read > 0) onChunk(buffer.copyOf(read))
            }
            record.stop()
            echoCanceler?.release()
            noiseSuppressor?.release()
            record.release()
        }, "AudioCapture").apply { start() }
    }

    fun stop() {
        running = false
        thread?.join()
        thread = null
    }

    private companion object {
        const val SAMPLE_RATE = 16_000
        const val CHUNK_BYTES = 1_280 // 40 ms
    }
}
