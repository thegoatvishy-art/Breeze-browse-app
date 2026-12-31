package app.breeze.browser.data

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.EnumMap
import java.util.concurrent.ConcurrentHashMap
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
 * Low-latency polyphonic UI sound effects powered by Android [SoundPool].
 * Synthesizes compact PCM WAV clips once into `cacheDir/breeze_sfx/` and preloads
 * them so rapid taps and swipes play immediately (< 5 ms) without blocking or dropping.
 */
object BreezeSoundEffects {

    private const val SAMPLE_RATE = 44_100
    private const val CACHE_SUBDIR = "breeze_sfx_v2"

    private val initExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "breeze-sfx-init").apply {
            isDaemon = true
            priority = Thread.NORM_PRIORITY
        }
    }

    private val initLock = Any()
    @Volatile
    private var initialized = false
    @Volatile
    private var soundPool: SoundPool? = null
    private val sampleIds = EnumMap<BreezeSoundEvent, Int>(BreezeSoundEvent::class.java)
    private val sampleIdToEvent = ConcurrentHashMap<Int, BreezeSoundEvent>()
    private val loadedSampleIds = ConcurrentHashMap<Int, Boolean>()
    private val pendingPlayEvents = ConcurrentHashMap<BreezeSoundEvent, Boolean>()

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

    /** Pre-warms the SoundPool and synthesized clips off the main thread. */
    fun warmUp(context: Context?) {
        val appCtx = context?.applicationContext ?: return
        if (initialized && soundPool != null) return
        ensureInitializedAsync(appCtx)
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

        val pool = soundPool
        val sampleId = synchronized(sampleIds) { sampleIds[event] }
        if (pool != null && sampleId != null && loadedSampleIds[sampleId] == true) {
            val streamId = runCatching {
                pool.play(sampleId, 1.0f, 1.0f, if (event == BreezeSoundEvent.TAP) 1 else 2, 0, 1.0f)
            }.getOrDefault(0)
            if (streamId != 0) return
        }

        // Queue play as soon as the clip finishes loading on cold launch.
        pendingPlayEvents[event] = true
        ensureInitializedAsync(appCtx)
    }

    private fun ensureInitializedAsync(appCtx: Context) {
        synchronized(initLock) {
            if (initialized && soundPool != null) return
            initialized = true
        }
        initExecutor.execute {
            runCatching {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val pool = SoundPool.Builder()
                    .setMaxStreams(8)
                    .setAudioAttributes(attrs)
                    .build()
                pool.setOnLoadCompleteListener { sp, sampleId, status ->
                    if (status == 0) {
                        loadedSampleIds[sampleId] = true
                        val event = sampleIdToEvent[sampleId]
                        if (event != null && pendingPlayEvents.remove(event) == true && isEnabled(event)) {
                            runCatching {
                                sp.play(sampleId, 1.0f, 1.0f, if (event == BreezeSoundEvent.TAP) 1 else 2, 0, 1.0f)
                            }
                        }
                    }
                }

                val dir = File(appCtx.cacheDir, CACHE_SUBDIR).apply { mkdirs() }
                soundPool = pool

                for (event in BreezeSoundEvent.entries) {
                    val wavFile = File(dir, "${event.name.lowercase()}.wav")
                    if (!wavFile.exists() || wavFile.length() < 44L) {
                        val pcm = synthesizeEvent(event)
                        writeWavFile(wavFile, pcm, SAMPLE_RATE)
                    }
                    val id = pool.load(wavFile.absolutePath, 1)
                    if (id > 0) {
                        synchronized(sampleIds) {
                            sampleIds[event] = id
                        }
                        sampleIdToEvent[id] = event
                    }
                }
            }.onFailure { err ->
                synchronized(initLock) { initialized = false }
                CrashDiagnosticsLogger.logError("SoundEffects", "SoundPool init failed", err)
            }
        }
    }

    private fun writeWavFile(file: File, pcm: ShortArray, sampleRate: Int) {
        val dataSize = pcm.size * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + dataSize)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM chunk size
            putShort(1) // PCM format
            putShort(1) // Mono
            putInt(sampleRate)
            putInt(sampleRate * 2) // Byte rate
            putShort(2) // Block align
            putShort(16) // Bits per sample
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataSize)
        }
        val body = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
        for (sample in pcm) body.putShort(sample)
        FileOutputStream(file).use { out ->
            out.write(header.array())
            out.write(body.array())
        }
    }

    /** Generates a soft, pleasant PCM waveform with exponential envelope to eliminate pops/clicks. */
    internal fun synthesizeEvent(event: BreezeSoundEvent): ShortArray {
        return when (event) {
            BreezeSoundEvent.HOME_SWIPE_SEARCH ->
                // Airy ascending two-note pluck
                concat(
                    tone(freqHz = 523.25, durationMs = 70, gain = 0.55, decay = 5.0),
                    tone(freqHz = 783.99, durationMs = 120, gain = 0.58, decay = 4.5)
                )
            BreezeSoundEvent.DOWNLOAD_COMPLETE ->
                // Bright pleasant triad chime (C5 -> E5 -> G5)
                concat(
                    tone(freqHz = 523.25, durationMs = 95, gain = 0.58, decay = 4.8),
                    tone(freqHz = 659.25, durationMs = 100, gain = 0.60, decay = 4.4),
                    tone(freqHz = 783.99, durationMs = 190, gain = 0.64, decay = 3.5)
                )
            BreezeSoundEvent.DOWNLOAD_START ->
                // Subtle warm downward-then-settled confirmation tone
                concat(
                    tone(freqHz = 440.0, durationMs = 65, gain = 0.54, decay = 5.5),
                    tone(freqHz = 587.33, durationMs = 105, gain = 0.56, decay = 4.6)
                )
            BreezeSoundEvent.PAGE_SWIPE_REFRESH ->
                // Light crisp water-drop sweep
                sweep(startHz = 420.0, endHz = 780.0, durationMs = 120, gain = 0.52)
            BreezeSoundEvent.TAB_CLOSE ->
                // Soft downward whoosh-pop
                sweep(startHz = 540.0, endHz = 230.0, durationMs = 105, gain = 0.54)
            BreezeSoundEvent.TAB_SWIPE ->
                // Crisp audible brushed swipe tick
                sweep(startHz = 380.0, endHz = 620.0, durationMs = 64, gain = 0.58)
            BreezeSoundEvent.TAP ->
                // Clean, crisp glass tap click
                tone(freqHz = 760.0, durationMs = 36, gain = 0.56, decay = 6.8)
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
            val attack = (progress / 0.10).coerceIn(0.0, 1.0)
            val env = attack * exp(-4.0 * progress)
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
}
