package app.breeze.browser.data

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.ToneGenerator
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

enum class BreezeSoundEvent {
    HOME_SWIPE_SEARCH,
    DOWNLOAD_COMPLETE,
    DOWNLOAD_START,
    PAGE_SWIPE_REFRESH,
    TAB_CLOSE,
    TAB_SWIPE,
    TAP
}

/**
 * Ultra-lightweight pure-Android synthesized UI sound effects (zero bundled MP3/OGG assets).
 * Plays gentle harmonic chimes on a single daemon thread routed to STREAM_MUSIC so sounds
 * remain audible whenever media volume is enabled.
 */
object BreezeSoundEffects {

    private const val SAMPLE_RATE = 44_100
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "breeze-sfx").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY + 2
        }
    }

    @Volatile
    var currentSettings: SoundSettingsState = SoundSettingsState()

    fun isEnabled(event: BreezeSoundEvent, settings: SoundSettingsState = currentSettings): Boolean {
        return when (event) {
            BreezeSoundEvent.HOME_SWIPE_SEARCH -> settings.homeSwipeSearchSound
            BreezeSoundEvent.DOWNLOAD_COMPLETE -> settings.downloadCompleteSound
            BreezeSoundEvent.DOWNLOAD_START -> settings.downloadStartSound
            BreezeSoundEvent.PAGE_SWIPE_REFRESH -> settings.pageSwipeRefreshSound
            BreezeSoundEvent.TAB_CLOSE -> settings.tabCloseSound
            BreezeSoundEvent.TAB_SWIPE -> settings.tabSwipeSound
            BreezeSoundEvent.TAP -> settings.tapSound
        }
    }

    fun play(
        context: Context?,
        event: BreezeSoundEvent,
        settings: SoundSettingsState = currentSettings
    ) {
        if (!isEnabled(event, settings)) return
        val appCtx = context?.applicationContext ?: return
        val am = appCtx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val musicVolume = runCatching { am.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrDefault(1)
        if (musicVolume <= 0) return

        executor.execute {
            runCatching {
                val samples = synthesizeEvent(event)
                if (!playPcm(samples)) {
                    playToneFallback(event)
                }
            }.onFailure { err ->
                CrashDiagnosticsLogger.logError("SoundEffects", "Playback failed for $event", err)
                runCatching { playToneFallback(event) }
            }
        }
    }

    /** Generates a soft, pleasant PCM waveform with exponential envelope to eliminate pops/clicks. */
    internal fun synthesizeEvent(event: BreezeSoundEvent): ShortArray {
        return when (event) {
            BreezeSoundEvent.HOME_SWIPE_SEARCH ->
                // Airy ascending two-note pluck
                concat(
                    tone(freqHz = 523.25, durationMs = 70, gain = 0.44, decay = 5.2),
                    tone(freqHz = 783.99, durationMs = 120, gain = 0.46, decay = 4.6)
                )
            BreezeSoundEvent.DOWNLOAD_COMPLETE ->
                // Bright pleasant triad chime (C5 -> E5 -> G5)
                concat(
                    tone(freqHz = 523.25, durationMs = 95, gain = 0.46, decay = 5.0),
                    tone(freqHz = 659.25, durationMs = 100, gain = 0.48, decay = 4.5),
                    tone(freqHz = 783.99, durationMs = 190, gain = 0.52, decay = 3.5)
                )
            BreezeSoundEvent.DOWNLOAD_START ->
                // Subtle warm downward-then-settled confirmation tone
                concat(
                    tone(freqHz = 440.0, durationMs = 65, gain = 0.42, decay = 5.8),
                    tone(freqHz = 587.33, durationMs = 105, gain = 0.45, decay = 4.8)
                )
            BreezeSoundEvent.PAGE_SWIPE_REFRESH ->
                // Light crisp water-drop sweep
                sweep(startHz = 420.0, endHz = 780.0, durationMs = 120, gain = 0.40)
            BreezeSoundEvent.TAB_CLOSE ->
                // Soft downward whoosh-pop
                sweep(startHz = 540.0, endHz = 230.0, durationMs = 105, gain = 0.42)
            BreezeSoundEvent.TAB_SWIPE ->
                // Whisper-short brushed tick
                sweep(startHz = 360.0, endHz = 520.0, durationMs = 52, gain = 0.38)
            BreezeSoundEvent.TAP ->
                // Clean soft glass click
                tone(freqHz = 680.0, durationMs = 34, gain = 0.38, decay = 7.5)
        }
    }

    private fun tone(freqHz: Double, durationMs: Int, gain: Double, decay: Double): ShortArray {
        val count = (SAMPLE_RATE * durationMs) / 1000
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val progress = i.toDouble() / count.coerceAtLeast(1)
            val attack = (progress / 0.08).coerceIn(0.0, 1.0)
            val env = attack * exp(-decay * progress)
            // Fundamental + soft 2nd harmonic for warm chime texture
            val wave = sin(2.0 * PI * freqHz * t) * 0.82 + sin(4.0 * PI * freqHz * t) * 0.18
            out[i] = (wave * env * gain * Short.MAX_VALUE).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    private fun sweep(startHz: Double, endHz: Double, durationMs: Int, gain: Double): ShortArray {
        val count = (SAMPLE_RATE * durationMs) / 1000
        val out = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val progress = i.toDouble() / count.coerceAtLeast(1)
            val freq = startHz + (endHz - startHz) * progress
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val attack = (progress / 0.12).coerceIn(0.0, 1.0)
            val env = attack * exp(-4.4 * progress)
            out[i] = (sin(phase) * env * gain * Short.MAX_VALUE).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    private fun concat(vararg parts: ShortArray): ShortArray {
        val total = parts.sumOf { it.size }
        val result = ShortArray(total)
        var offset = 0
        for (p in parts) {
            p.copyInto(result, offset)
            offset += p.size
        }
        return result
    }

    private fun playPcm(samples: ShortArray): Boolean {
        if (samples.isEmpty()) return false
        val byteLen = samples.size * 2
        val minBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).takeIf { it > 0 } ?: byteLen
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(SAMPLE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()

        // Try MODE_STATIC first with exact sample length (avoids trailing silence / OEM truncation).
        if (playWithMode(attrs, format, samples, byteLen, AudioTrack.MODE_STATIC)) return true
        // Fall back to MODE_STREAM with >= minBuf if the device rejects small static buffers.
        return playWithMode(attrs, format, samples, maxOf(byteLen, minBuf), AudioTrack.MODE_STREAM)
    }

    private fun playWithMode(
        attrs: AudioAttributes,
        format: AudioFormat,
        samples: ShortArray,
        bufferBytes: Int,
        mode: Int
    ): Boolean {
        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(format)
                .setBufferSizeInBytes(bufferBytes)
                .setTransferMode(mode)
                .build()
        }.getOrNull() ?: return false

        if (track.state != AudioTrack.STATE_INITIALIZED) {
            runCatching { track.release() }
            return false
        }

        return try {
            runCatching { track.setVolume(AudioTrack.getMaxVolume()) }
            val written = if (mode == AudioTrack.MODE_STATIC) {
                val n = track.write(samples, 0, samples.size)
                if (n <= 0) return false
                track.play()
                n
            } else {
                track.play()
                track.write(samples, 0, samples.size, AudioTrack.WRITE_BLOCKING)
            }
            if (written <= 0) return false
            val sleepMs = (samples.size * 1000L) / SAMPLE_RATE + 50L
            Thread.sleep(sleepMs)
            true
        } catch (err: Throwable) {
            CrashDiagnosticsLogger.logError("SoundEffects", "AudioTrack mode=$mode failed", err)
            false
        } finally {
            runCatching { track.stop() }
            runCatching { track.release() }
        }
    }

    private fun playToneFallback(event: BreezeSoundEvent) {
        val toneType = when (event) {
            BreezeSoundEvent.DOWNLOAD_COMPLETE -> ToneGenerator.TONE_PROP_ACK
            BreezeSoundEvent.DOWNLOAD_START -> ToneGenerator.TONE_PROP_BEEP2
            BreezeSoundEvent.HOME_SWIPE_SEARCH,
            BreezeSoundEvent.PAGE_SWIPE_REFRESH -> ToneGenerator.TONE_PROP_BEEP
            BreezeSoundEvent.TAB_CLOSE,
            BreezeSoundEvent.TAB_SWIPE,
            BreezeSoundEvent.TAP -> ToneGenerator.TONE_SUP_PIP
        }
        val durationMs = when (event) {
            BreezeSoundEvent.DOWNLOAD_COMPLETE -> 160
            BreezeSoundEvent.TAP -> 35
            else -> 75
        }
        val gen = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 45) }.getOrNull() ?: return
        try {
            gen.startTone(toneType, durationMs)
            Thread.sleep(durationMs + 30L)
        } finally {
            runCatching { gen.release() }
        }
    }
}
