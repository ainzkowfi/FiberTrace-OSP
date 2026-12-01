package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

enum class SoundCue {
    DELETE_WARNING,
    DELETE_CONFIRMED,
    SUCCESS_SAVE,
    DROP_DOT,
    UNDO_STEP,
    SNAP_LOCK,
    ERROR_ALERT,
    TAP_TICK
}

/**
 * Lightweight, zero-asset PCM synthesizer for field-grade audio feedback.
 * Safe in headless/unit-test environments and guarded by [enabled].
 */
class SoundEffectsManager {

    @Volatile
    var enabled: Boolean = true

    private val executor = Executors.newSingleThreadScheduledExecutor { runnable ->
        Thread(runnable, "FiberTrace-Audio").apply { isDaemon = true }
    }
    private val cache = ConcurrentHashMap<SoundCue, ShortArray>()
    private var activeTrack: AudioTrack? = null
    private var releaseTask: ScheduledFuture<*>? = null

    fun play(cue: SoundCue) {
        if (!enabled) return
        runCatching {
            executor.execute {
                playInternal(cue)
            }
        }
    }

    private fun playInternal(cue: SoundCue) {
        runCatching {
            releaseTask?.cancel(false)
            activeTrack?.let { prev ->
                runCatching { prev.pause() }
                runCatching { prev.flush() }
                runCatching { prev.release() }
            }
            activeTrack = null

            val pcm = cache.getOrPut(cue) { buildWaveform(cue) }
            if (pcm.isEmpty()) return

            val byteSize = pcm.size * 2
            val minBuf = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuf <= 0) return

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(SAMPLE_RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(maxOf(byteSize, minBuf))
                .build()

            track.write(pcm, 0, pcm.size)
            track.play()
            activeTrack = track

            val durationMs = ((pcm.size.toDouble() / SAMPLE_RATE) * 1000.0).roundToInt().toLong() + 120L
            releaseTask = executor.schedule({
                if (activeTrack === track) {
                    runCatching { track.stop() }
                    runCatching { track.release() }
                    activeTrack = null
                }
            }, durationMs, TimeUnit.MILLISECONDS)
        }
    }

    fun release() {
        runCatching {
            executor.execute {
                releaseTask?.cancel(false)
                activeTrack?.let { track ->
                    runCatching { track.stop() }
                    runCatching { track.release() }
                }
                activeTrack = null
            }
            executor.shutdown()
        }
    }

    companion object {
        const val SAMPLE_RATE = 24_000

        fun buildWaveform(cue: SoundCue): ShortArray {
            return when (cue) {
                SoundCue.DELETE_WARNING -> concat(
                    toneSweep(587.0, 523.0, durationMs = 65, amplitude = 0.42f),
                    silence(ms = 22),
                    toneSweep(415.0, 349.0, durationMs = 85, amplitude = 0.46f)
                )
                SoundCue.DELETE_CONFIRMED -> concat(
                    toneSweep(440.0, 293.66, durationMs = 95, amplitude = 0.55f, addSubHarmonic = true),
                    silence(ms = 18),
                    toneSweep(261.63, 164.81, durationMs = 125, amplitude = 0.58f, addSubHarmonic = true)
                )
                SoundCue.SUCCESS_SAVE -> concat(
                    toneSweep(523.25, 523.25, durationMs = 75, amplitude = 0.42f),
                    silence(ms = 16),
                    toneSweep(783.99, 783.99, durationMs = 135, amplitude = 0.48f)
                )
                SoundCue.DROP_DOT -> toneSweep(
                    startHz = 932.33,
                    endHz = 1174.66,
                    durationMs = 48,
                    amplitude = 0.36f
                )
                SoundCue.UNDO_STEP -> toneSweep(
                    startHz = 622.25,
                    endHz = 415.30,
                    durationMs = 62,
                    amplitude = 0.36f
                )
                SoundCue.SNAP_LOCK -> concat(
                    toneSweep(587.33, 587.33, durationMs = 48, amplitude = 0.38f),
                    silence(ms = 12),
                    toneSweep(880.00, 880.00, durationMs = 48, amplitude = 0.42f),
                    silence(ms = 12),
                    toneSweep(1174.66, 1174.66, durationMs = 85, amplitude = 0.45f)
                )
                SoundCue.ERROR_ALERT -> concat(
                    toneSweep(220.0, 210.0, durationMs = 70, amplitude = 0.52f, addSubHarmonic = true),
                    silence(ms = 40),
                    toneSweep(196.0, 174.61, durationMs = 90, amplitude = 0.52f, addSubHarmonic = true)
                )
                SoundCue.TAP_TICK -> toneSweep(
                    startHz = 1100.0,
                    endHz = 760.0,
                    durationMs = 24,
                    amplitude = 0.22f
                )
            }
        }

        private fun silence(ms: Int): ShortArray {
            val count = (SAMPLE_RATE * ms / 1000).coerceAtLeast(0)
            return ShortArray(count)
        }

        private fun toneSweep(
            startHz: Double,
            endHz: Double,
            durationMs: Int,
            amplitude: Float,
            addSubHarmonic: Boolean = false
        ): ShortArray {
            val count = (SAMPLE_RATE * durationMs / 1000).coerceAtLeast(1)
            val out = ShortArray(count)
            val attackSamples = min(count / 3, (SAMPLE_RATE * 6) / 1000).coerceAtLeast(1)
            val releaseSamples = min(count / 2, (SAMPLE_RATE * 16) / 1000).coerceAtLeast(1)

            var phase = 0.0
            var subPhase = 0.0
            for (i in 0 until count) {
                val t = i.toDouble() / count
                val freq = startHz + (endHz - startHz) * t
                phase += (2.0 * PI * freq) / SAMPLE_RATE
                subPhase += (2.0 * PI * (freq * 0.5)) / SAMPLE_RATE

                val attackEnv = if (i < attackSamples) i.toDouble() / attackSamples else 1.0
                val releaseIdx = count - 1 - i
                val releaseEnv = if (releaseIdx < releaseSamples) releaseIdx.toDouble() / releaseSamples else 1.0
                val env = attackEnv * releaseEnv

                val wave = if (addSubHarmonic) {
                    (sin(phase) * 0.72 + sin(subPhase) * 0.28)
                } else {
                    sin(phase)
                }
                val sample = (wave * amplitude * env * Short.MAX_VALUE).roundToInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                out[i] = sample.toShort()
            }
            return out
        }

        private fun concat(vararg parts: ShortArray): ShortArray {
            val total = parts.sumOf { it.size }
            val result = ShortArray(total)
            var offset = 0
            for (part in parts) {
                part.copyInto(result, offset)
                offset += part.size
            }
            return result
        }
    }
}
