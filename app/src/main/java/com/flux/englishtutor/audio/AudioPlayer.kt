/*
 * Streaming playback of the tutor's voice: PCM 16-bit mono 24 kHz, at a fixed speed.
 * HOW: A writer thread drains a queue into AudioTrack in 20 ms slices. interrupt() bumps a
 * generation counter so the writer abandons the current chunk, then drops the queue and the
 * track's buffered audio (barge-in). The speed is applied with PlaybackParams (pitch 1.0, so
 * the voice is time-stretched, not lowered). isSpeaking() estimates the end of playback from
 * the duration of the enqueued audio divided by the speed.
 */
package com.flux.englishtutor.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.PlaybackParams
import android.os.SystemClock
import java.util.concurrent.LinkedBlockingQueue

class AudioPlayer(private val speed: Float) {

    private val track = AudioTrack.Builder()
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build(),
        )
        .setAudioFormat(
            AudioFormat.Builder()
                .setSampleRate(SAMPLE_RATE)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .build(),
        )
        .setTransferMode(AudioTrack.MODE_STREAM)
        .setBufferSizeInBytes(
            maxOf(
                AudioTrack.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT),
                SLICE_BYTES * 4,
            ),
        )
        .build()

    private val queue = LinkedBlockingQueue<ByteArray>()
    @Volatile private var running = true
    @Volatile private var generation = 0
    @Volatile private var playbackEndsAt = 0L

    private val writer = Thread({
        while (running) {
            val chunk = queue.take()
            val chunkGeneration = generation
            var offset = 0
            while (offset < chunk.size && chunkGeneration == generation) {
                val written = track.write(chunk, offset, minOf(SLICE_BYTES, chunk.size - offset))
                if (written <= 0) break
                offset += written
            }
        }
    }, "AudioPlayer")

    fun start() {
        track.playbackParams = PlaybackParams().setSpeed(speed).setPitch(1.0f)
        track.play()
        writer.start()
    }

    fun enqueue(pcm: ByteArray) {
        val now = SystemClock.elapsedRealtime()
        playbackEndsAt = maxOf(now, playbackEndsAt) + (pcm.size * 1000f / (BYTES_PER_SECOND * speed)).toLong()
        queue.put(pcm)
    }

    /** Barge-in: stops the current audio and discards everything queued. */
    @Synchronized
    fun interrupt() {
        generation++
        playbackEndsAt = 0
        queue.clear()
        track.pause()
        track.flush()
        track.play()
    }

    fun isSpeaking(): Boolean = SystemClock.elapsedRealtime() < playbackEndsAt

    @Synchronized
    fun release() {
        running = false
        generation++
        queue.clear()
        queue.put(ByteArray(0)) // wakes the writer so it can exit
        writer.join()
        track.stop()
        track.release()
    }

    private companion object {
        const val SAMPLE_RATE = 24_000
        const val BYTES_PER_SECOND = SAMPLE_RATE * 2
        const val SLICE_BYTES = 960 // 20 ms
    }
}
