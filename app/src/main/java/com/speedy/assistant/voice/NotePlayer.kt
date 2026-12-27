package com.speedy.assistant.voice

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** Приклади на уроці музики: м'який "піаніно-подібний" тон (обертони чутно й на маленькому динаміку). */
object NotePlayer {
    const val RATE = 22_050
    private val HARMONICS = floatArrayOf(1f, 0.55f, 0.3f, 0.15f, 0.08f)

    fun synth(midi: Int, ms: Int): ShortArray {
        val hz = 440.0 * 2.0.pow((midi - 69) / 12.0)
        val n = ms * RATE / 1000
        val attack = RATE * 6 / 1000
        val release = min(n / 4, RATE * 40 / 1000).coerceAtLeast(1)
        val total = HARMONICS.sum()
        return ShortArray(n) { i ->
            val t = i.toDouble() / RATE
            var v = 0.0
            for (h in HARMONICS.indices) {
                val f = hz * (h + 1)
                if (f < RATE / 2) v += HARMONICS[h] * exp(-t * (1.6 + h)) * sin(2 * PI * f * t)
            }
            val envelope = min(1.0, min(i.toDouble() / attack, (n - 1 - i).toDouble() / release))
            (v / total * envelope * 0.8 * Short.MAX_VALUE).toInt().toShort()
        }
    }

    /** Кілька нот разом. */
    fun chord(midis: List<Int>, ms: Int): ShortArray {
        if (midis.size == 1) return synth(midis[0], ms)
        val parts = midis.map { synth(it, ms) }
        val gain = 1.0 / midis.size.toDouble().pow(0.7)
        return ShortArray(parts[0].size) { i -> (parts.sumOf { it[i].toInt() } * gain).toInt().coerceIn(-32767, 32767).toShort() }
    }

    /** Зіграти поспіль (висоти, мс); [onNote] — почалась нота з таким номером. */
    suspend fun play(notes: List<Pair<List<Int>, Int>>, onNote: (Int) -> Unit = {}) = withContext(Dispatchers.IO) {
        if (notes.isEmpty()) return@withContext
        val buffer = maxOf(AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT), RATE / 5 * 2)
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(buffer)
            .build()
        try {
            track.play()
            notes.forEachIndexed { i, (midi, ms) ->
                onNote(i)
                val pcm = chord(midi, ms)
                var pos = 0
                while (pos < pcm.size) {
                    ensureActive() // дотик — замовкнути одразу
                    val n = track.write(pcm, pos, min(CHUNK, pcm.size - pos))
                    if (n <= 0) return@withContext
                    pos += n
                }
            }
            // Дограти хвіст буфера (короткий фрагмент інакше не почав би звучати).
            val silence = ShortArray(CHUNK)
            var tail = buffer / 2
            while (tail > 0) { ensureActive(); val n = track.write(silence, 0, min(CHUNK, tail)); if (n <= 0) break; tail -= n }
        } finally {
            track.release()
        }
    }

    private const val CHUNK = RATE / 20
}
