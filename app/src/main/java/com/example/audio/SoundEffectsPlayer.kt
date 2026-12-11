package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

class SoundEffectsPlayer(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val soundIds = ConcurrentHashMap<SoundEffect, Int>()

    @Volatile
    private var soundEnabled: Boolean = true

    @Volatile
    private var isReleased: Boolean = false

    private val soundPool: SoundPool? = try {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        SoundPool.Builder()
            .setMaxStreams(6)
            .setAudioAttributes(attrs)
            .build()
    } catch (_: Throwable) {
        null
    }

    init {
        prepareSoundsAsync()
    }

    fun setSoundEnabled(enabled: Boolean) {
        soundEnabled = enabled
    }

    fun play(effect: SoundEffect, comboLevel: Int = 1) {
        if (!soundEnabled || isReleased) return
        val pool = soundPool ?: return
        val soundId = soundIds[effect] ?: return
        val rate = if (effect == SoundEffect.LINE_CLEAR) {
            (1.0f + ((comboLevel - 1).coerceIn(0, 5) * 0.08f))
        } else {
            1.0f
        }
        try {
            pool.play(soundId, 0.85f, 0.85f, 1, 0, rate)
        } catch (_: Throwable) {
            // Safe no-op on restricted audio devices
        }
    }

    fun release() {
        isReleased = true
        scope.cancel()
        try {
            soundPool?.release()
        } catch (_: Throwable) {
        }
        soundIds.clear()
    }

    private fun prepareSoundsAsync() {
        val pool = soundPool ?: return
        scope.launch {
            try {
                val sfxDir = File(appContext.cacheDir, "sfx").apply { mkdirs() }
                SoundEffect.entries.forEach { effect ->
                    if (isReleased) return@launch
                    val wavFile = File(sfxDir, "sfx_${effect.name.lowercase()}.wav")
                    if (!wavFile.exists() || wavFile.length() == 0L) {
                        val samples = synthesizeSamples(effect)
                        writeWavFile(wavFile, samples, SAMPLE_RATE)
                    }
                    val loadedId = pool.load(wavFile.absolutePath, 1)
                    if (loadedId != 0) {
                        soundIds[effect] = loadedId
                    }
                }
            } catch (_: Throwable) {
                // Keep gameplay unaffected if audio cache cannot be initialized
            }
        }
    }

    private fun synthesizeSamples(effect: SoundEffect): ShortArray {
        return when (effect) {
            SoundEffect.PICKUP -> generateToneSweep(
                durationMs = 45,
                startFreq = 420.0,
                endFreq = 620.0,
                amplitude = 0.45,
                decay = 10.0
            )
            SoundEffect.PLACE -> generateLayeredThud(
                durationMs = 75,
                startFreq = 220.0,
                endFreq = 115.0,
                amplitude = 0.65
            )
            SoundEffect.INVALID -> generateDoublePulse(
                durationMs = 110,
                freq = 145.0,
                amplitude = 0.45
            )
            SoundEffect.LINE_CLEAR -> generateArpeggio(
                notesHz = listOf(523.25, 659.25, 783.99, 1046.50),
                noteMs = 68,
                amplitude = 0.55
            )
            SoundEffect.NEW_TRAY -> generateArpeggio(
                notesHz = listOf(440.0, 587.33),
                noteMs = 42,
                amplitude = 0.35
            )
            SoundEffect.NEW_HIGH_SCORE -> generateArpeggio(
                notesHz = listOf(523.25, 659.25, 783.99, 1046.50, 1318.51),
                noteMs = 85,
                amplitude = 0.65
            )
            SoundEffect.GAME_OVER -> generateArpeggio(
                notesHz = listOf(392.0, 329.63, 261.63),
                noteMs = 130,
                amplitude = 0.50
            )
        }
    }

    private fun generateToneSweep(
        durationMs: Int,
        startFreq: Double,
        endFreq: Double,
        amplitude: Double,
        decay: Double
    ): ShortArray {
        val count = (SAMPLE_RATE * durationMs) / 1000
        val out = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / count
            val freq = startFreq + (endFreq - startFreq) * t
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val attack = (i / (SAMPLE_RATE * 0.004)).coerceAtMost(1.0)
            val env = attack * exp(-decay * t)
            val wave = sin(phase) * 0.8 + sin(phase * 2.0) * 0.2
            out[i] = (wave * amplitude * env * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun generateLayeredThud(
        durationMs: Int,
        startFreq: Double,
        endFreq: Double,
        amplitude: Double
    ): ShortArray {
        val count = (SAMPLE_RATE * durationMs) / 1000
        val out = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / count
            val freq = startFreq + (endFreq - startFreq) * t
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val attack = (i / (SAMPLE_RATE * 0.003)).coerceAtMost(1.0)
            val env = attack * exp(-7.5 * t)
            val wave = sin(phase) * 0.75 + sin(phase * 1.5) * 0.25
            out[i] = (wave * amplitude * env * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun generateDoublePulse(
        durationMs: Int,
        freq: Double,
        amplitude: Double
    ): ShortArray {
        val count = (SAMPLE_RATE * durationMs) / 1000
        val out = ShortArray(count)
        val half = count / 2
        for (i in 0 until count) {
            val localIdx = if (i < half) i else i - half
            val localT = localIdx.toDouble() / half
            val env = if (localT > 0.75) 0.0 else sin(PI * (localT / 0.75))
            val phase = 2.0 * PI * freq * (i.toDouble() / SAMPLE_RATE)
            val wave = sin(phase) * 0.7 + sin(phase * 2.0) * 0.3
            out[i] = (wave * amplitude * env * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun generateArpeggio(
        notesHz: List<Double>,
        noteMs: Int,
        amplitude: Double
    ): ShortArray {
        val samplesPerNote = (SAMPLE_RATE * noteMs) / 1000
        val total = samplesPerNote * notesHz.size
        val out = ShortArray(total)
        notesHz.forEachIndexed { idx, freq ->
            val start = idx * samplesPerNote
            for (i in 0 until samplesPerNote) {
                val t = i.toDouble() / samplesPerNote
                val attack = (i / (SAMPLE_RATE * 0.005)).coerceAtMost(1.0)
                val env = attack * exp(-3.5 * t)
                val phase = 2.0 * PI * freq * (i.toDouble() / SAMPLE_RATE)
                val wave = sin(phase) * 0.75 + sin(phase * 2.0) * 0.2 + sin(phase * 3.0) * 0.05
                out[start + i] = (wave * amplitude * env * Short.MAX_VALUE).toInt().toShort()
            }
        }
        return out
    }

    private fun writeWavFile(file: File, samples: ShortArray, sampleRate: Int) {
        val byteDataSize = samples.size * 2
        val headerSize = 44
        val buffer = ByteBuffer.allocate(headerSize + byteDataSize).order(ByteOrder.LITTLE_ENDIAN)

        // RIFF header
        buffer.put("RIFF".toByteArray(Charsets.US_ASCII))
        buffer.putInt(36 + byteDataSize)
        buffer.put("WAVE".toByteArray(Charsets.US_ASCII))
        // fmt subchunk
        buffer.put("fmt ".toByteArray(Charsets.US_ASCII))
        buffer.putInt(16) // PCM subchunk size
        buffer.putShort(1) // PCM format
        buffer.putShort(1) // Mono
        buffer.putInt(sampleRate)
        buffer.putInt(sampleRate * 2) // Byte rate
        buffer.putShort(2) // Block align
        buffer.putShort(16) // Bits per sample
        // data subchunk
        buffer.put("data".toByteArray(Charsets.US_ASCII))
        buffer.putInt(byteDataSize)
        for (sample in samples) {
            buffer.putShort(sample)
        }

        FileOutputStream(file).use { fos ->
            fos.write(buffer.array())
        }
    }

    companion object {
        private const val SAMPLE_RATE = 22050
    }
}
