package com.speedy.assistant.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import com.speedy.assistant.school.HeardNote
import com.speedy.assistant.school.MusicEar
import kotlin.math.ln
import kotlin.math.sqrt

/** Висота звуку інструмента (YIN): точніша й ширша за [Pitch], що для голосу. */
object NotePitch {
    private const val MIN_HZ = 150f
    private const val MAX_HZ = 2300f
    /** Нижче — чіткий тон; мова, шум і стукіт дають більше. */
    private const val CLEAR = 0.2f

    /** Наскільки чіткий тон в останньому кадрі (0 — ідеальний, від [CLEAR] — ні): для журналу. */
    @Volatile var lastClarity = 1f
        private set

    /** Гц або null — не чіткий тон. */
    fun estimate(s: FloatArray, rate: Int): Float? {
        val maxLag = (rate / MIN_HZ).toInt() + 1
        val minLag = (rate / MAX_HZ).toInt()
        val window = s.size - maxLag - 1
        if (window < maxLag) return null
        val d = FloatArray(maxLag + 2)
        var sum = 0f
        for (lag in 1..maxLag + 1) {
            var acc = 0f
            for (i in 0 until window) {
                val x = s[i] - s[i + lag]
                acc += x * x
            }
            sum += acc
            d[lag] = if (sum > 0f) acc * lag / sum else 1f
        }
        var best = 1f
        for (i in minLag..maxLag) if (d[i] < best) best = d[i]
        lastClarity = best
        var lag = minLag
        while (lag <= maxLag) {
            if (d[lag] < CLEAR) {
                while (lag < maxLag && d[lag + 1] < d[lag]) lag++
                // Вершина параболи між сусідніми відліками: на високих нотах період — лише ~20 відліків.
                val a = d[lag - 1]; val b = d[lag]; val c = d[lag + 1]
                val bend = a - 2 * b + c
                val shift = if (bend > 0f) ((a - c) / (2 * bend)).coerceIn(-0.5f, 0.5f) else 0f
                return rate / (lag + shift)
            }
            lag++
        }
        return null
    }

    fun midi(hz: Float): Float = 69f + 12f * (ln(hz / 440f) / ln(2f))
}

/**
 * Смуга інструмента (~140 Гц – 4 кГц) перед визначенням висоти: гул кімнати й шипіння мікрофона J5 (тло
 * гучністю 200–400) інакше забивають тон синтезатора.
 */
class NoteFilter(rate: Int) {
    private val low = Biquad(rate, 140.0, highPass = true)
    private val low2 = Biquad(rate, 140.0, highPass = true)
    private val high = Biquad(rate, 4000.0, highPass = false)

    fun apply(x: Float): Float = high.apply(low2.apply(low.apply(x.toDouble()))).toFloat()

    /** Фільтр Баттерворта другого порядку. */
    private class Biquad(rate: Int, hz: Double, highPass: Boolean) {
        private val w = 2 * Math.PI * hz / rate
        private val cos = kotlin.math.cos(w)
        private val alpha = kotlin.math.sin(w) / sqrt(2.0)
        private val a0 = 1 + alpha
        private val b1 = (if (highPass) -(1 + cos) else 1 - cos) / a0
        private val b0 = kotlin.math.abs(b1) / 2
        private val a1 = -2 * cos / a0
        private val a2 = (1 - alpha) / a0
        private var x1 = 0.0; private var x2 = 0.0; private var y1 = 0.0; private var y2 = 0.0

        fun apply(x: Double): Double {
            val y = b0 * x + b1 * x1 + b0 * x2 - a1 * y1 - a2 * y2
            x2 = x1; x1 = x; y2 = y1; y1 = y
            return y
        }
    }
}

/**
 * Висоти кадрів → окремі ноти: рівний тон кілька кадрів поспіль (мова "пливе" й не проходить), а та сама
 * нота вдруге — коли звук стих або помітно погучнішав (клавішу натиснули знову).
 */
class NoteTracker {
    private var candidate = 0f
    private var count = 0
    private var startedAt = 0L
    private var current: Float? = null
    private var emittedAt = 0L
    private var lowRms = 0f
    private var quiet = 0

    fun feed(hz: Float?, rms: Float, atMs: Long): HeardNote? {
        if (hz == null || rms < MIN_RMS) {
            count = 0
            if (++quiet >= QUIET_FRAMES) current = null
            return null
        }
        quiet = 0
        val midi = NotePitch.midi(hz)
        val now = current
        if (now != null && MusicEar.classDistance(midi, now) < 0.5f) {
            count = 0
            if (atMs - emittedAt < ATTACK_MS) { lowRms = rms; return null }
            if (rms > lowRms * REATTACK) {
                emittedAt = atMs
                lowRms = rms
                return HeardNote(midi, atMs)
            }
            lowRms = minOf(lowRms, rms)
            return null
        }
        if (count > 0 && MusicEar.classDistance(midi, candidate) < 0.35f) count++
        else { candidate = midi; count = 1; startedAt = atMs }
        if (count < STABLE_FRAMES) return null
        current = midi
        count = 0
        emittedAt = atMs
        lowRms = rms
        return HeardNote(midi, startedAt)
    }

    private companion object {
        /** Кадр — ~23 мс. */
        const val STABLE_FRAMES = 3
        const val QUIET_FRAMES = 2
        const val ATTACK_MS = 120
        const val REATTACK = 1.5f
        const val MIN_RMS = 35f
    }
}

/**
 * Кілька нот разом: спектр кадру, далі по черзі — найсильніша нота з обертонами, її прибираємо, шукаємо
 * наступну. Ноти, що збігаються з чужим обертоном (октава, дуодецима), не розрізняє — див. MusicNote.separable.
 */
object ChordPitch {
    const val SIZE = 8192
    private const val LOW = 48
    private const val HIGH = 98
    private const val MAX_NOTES = 5
    private val WEIGHTS = floatArrayOf(1f, 0.7f, 0.5f, 0.35f, 0.25f, 0.2f)
    /** Слабша за найсильнішу в стільки разів — не нота, а залишок. */
    private const val RELATIVE = 0.2f
    /** Слабша за це — може бути призвуком (хвіст ноти, що стихає). */
    private const val FAINT = 0.45f
    private val hann = FloatArray(SIZE) { (0.5 - 0.5 * kotlin.math.cos(2 * Math.PI * it / (SIZE - 1))).toFloat() }

    class Tone(val midi: Int, val faint: Boolean)

    /** Ноти кадру, найгучніша — перша; порожньо — тиша чи шум (і коли натиснули все підряд). */
    fun estimate(s: FloatArray, rate: Int): List<Tone> {
        val re = FloatArray(SIZE) { s[it] * hann[it] }
        val im = FloatArray(SIZE)
        fft(re, im)
        val mag = FloatArray(SIZE / 2) { sqrt(re[it] * re[it] + im[it] * im[it]) }
        val bin = rate.toFloat() / SIZE
        val top = (5000 / bin).toInt()
        // Рівень шуму — медіана смуги інструмента.
        val floor = mag.copyOfRange((140 / bin).toInt(), top).also { it.sort() }.let { it[it.size / 2] }
        val loudest = mag.maxOrNull() ?: return emptyList()
        fun peak(hz: Float): Float {
            val half = maxOf(1.5f, hz * 0.02f / bin) // ±35 центів
            var best = 0f
            for (i in kotlin.math.ceil(hz / bin - half).toInt()..(hz / bin + half).toInt()) if (i in 1 until top && mag[i] > best) best = mag[i]
            return best
        }
        val found = mutableListOf<Tone>()
        var first = 0f
        while (found.size < MAX_NOTES) {
            var best = -1
            var bestScore = 0f
            for (m in LOW..HIGH) {
                val f = hz(m)
                val base = peak(f)
                // Без власного основного тону — це лише "підоктава" чужої ноти.
                if (base < loudest * 0.06f || base < floor * 8) continue
                var score = 0f
                for (h in WEIGHTS.indices) if (f * (h + 1) < 5000) score += WEIGHTS[h] * peak(f * (h + 1))
                if (score > bestScore) { bestScore = score; best = m }
            }
            if (best < 0 || bestScore < first * RELATIVE) break
            if (first == 0f) first = bestScore
            found += Tone(best, bestScore < first * FAINT)
            for (h in 1..16) {
                val c = hz(best) * h / bin
                val half = maxOf(3f, c * 0.022f)
                for (i in (c - half).toInt()..(c + half).toInt() + 1) if (i in 0 until mag.size) mag[i] = 0f
            }
        }
        return if (found.size == MAX_NOTES) emptyList() else found
    }

    private fun hz(midi: Int) = 440f * Math.pow(2.0, (midi - 69) / 12.0).toFloat()

    private fun fft(re: FloatArray, im: FloatArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) { val t = re[i]; re[i] = re[j]; re[j] = t; val u = im[i]; im[i] = im[j]; im[j] = u }
        }
        var len = 2
        while (len <= n) {
            val half = len / 2
            for (k in 0 until half) {
                val a = -2 * Math.PI * k / len
                val c = kotlin.math.cos(a).toFloat()
                val d = kotlin.math.sin(a).toFloat()
                var i = k
                while (i < n) {
                    val x = re[i + half] * c - im[i + half] * d
                    val y = re[i + half] * d + im[i + half] * c
                    re[i + half] = re[i] - x; im[i + half] = im[i] - y
                    re[i] += x; im[i] += y
                    i += len
                }
            }
            len *= 2
        }
    }
}

/** Гучність найтихішого уривка ~23 мс від [from] (коротший плутав би паузу з биттям двох нот). */
fun quietest(frame: FloatArray, from: Int): Float {
    var best = Float.MAX_VALUE
    for (start in from - 512..frame.size - 1024 step 256) {
        var sum = 0f
        for (i in start until start + 1024) sum += frame[i] * frame[i]
        best = minOf(best, sum)
    }
    return sqrt(best / 1024)
}

/** Набори нот за кадрами (~46 мс) → події "натиснули ще щось": нова нота в наборі чи новий удар. */
class ChordTracker {
    private var candidate = emptySet<Int>()
    private var count = 0
    private var current = emptySet<Int>()
    private var onsetAt = 0L
    private var lowRms = 0f
    /** Удар, про який ще не сказали. */
    private var attack = false
    private var attackAt = Long.MIN_VALUE / 2

    private fun classes(notes: Collection<Int>) = notes.map { Math.floorMod(it, 12) }.toSet()

    /** [rms] — гучність кроку, [dip] — найтихіший його уривок (~23 мс): пауза між двома натисканнями. */
    fun feed(tones: List<ChordPitch.Tone>, rms: Float, dip: Float, atMs: Long): HeardNote? {
        if (atMs - onsetAt < ATTACK_MS) lowRms = rms
        else if (rms > minOf(lowRms, dip) * REATTACK) { attack = true; attackAt = atMs; onsetAt = atMs; lowRms = rms }
        else lowRms = minOf(lowRms, dip)
        val set = if (rms < MIN_RMS) emptySet() else tones.map { it.midi }.toSet()
        if (classes(set) == classes(candidate)) count++ else { candidate = set; count = 1 }
        if (count < STABLE) return null
        val solid = tones.filter { !it.faint }.map { it.midi }
        // Тиха нота одразу після удару — натиснута (ліва рука під гучнішу праву); без удару — лише призвук.
        val fresh = classes(if (atMs - attackAt <= AFTER_ATTACK_MS) set else solid) - classes(current)
        // Удар чути раніше, ніж нова нота проступить у довгому кадрі, — трохи чекаємо, що саме натиснули.
        if (attack && set.isNotEmpty() && atMs - attackAt < FRAME_MS) return null
        if (set.isEmpty() || fresh.isEmpty() && !attack) { current = set; return null }
        current = set
        if (attack) onsetAt = attackAt else { onsetAt = atMs; lowRms = rms }
        attack = false
        return HeardNote(tones.first().midi.toFloat(), onsetAt, set, set - solid.toSet())
    }

    private companion object {
        const val STABLE = 3
        const val ATTACK_MS = 200
        const val AFTER_ATTACK_MS = 450
        const val FRAME_MS = 230
        const val REATTACK = 1.5f
        const val MIN_RMS = 35f
    }
}

/** Слухає синтезатор мікрофоном (слух Спіді має бути зупинено — мікрофон лише одному). */
class NoteEar(private val onNote: (HeardNote) -> Unit) {
    @Volatile private var thread: Thread? = null

    @SuppressLint("MissingPermission") // RECORD_AUDIO — основний дозвіл Спіді
    fun start(poly: Boolean = false): Boolean {
        stop()
        val minBuf = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = try {
            // Не MIC: там Samsung глушить шум, а рівний тон інструмента для нього — теж шум.
            AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuf, RATE * 2))
        } catch (e: Exception) {
            Log.w(TAG, "мікрофон недоступний", e)
            return false
        }
        if (rec.state != AudioRecord.STATE_INITIALIZED) { rec.release(); return false }
        thread = Thread({ if (poly) chords(rec) else loop(rec) }, "NoteEar").also { it.start() }
        return true
    }

    private fun loop(rec: AudioRecord) {
        val me = Thread.currentThread()
        try {
            rec.startRecording()
            val startedAt = android.os.SystemClock.uptimeMillis()
            val tracker = NoteTracker()
            val filter = NoteFilter(RATE)
            val frame = FloatArray(HOP * 2)
            val hop = ShortArray(HOP)
            var samples = 0L
            var loudest = 0f
            var tones = 0
            var clearest = 1f
            while (thread === me) {
                var read = 0
                while (read < HOP) {
                    val n = rec.read(hop, read, HOP - read)
                    if (n <= 0) return
                    read += n
                }
                System.arraycopy(frame, HOP, frame, 0, HOP)
                for (i in 0 until HOP) frame[HOP + i] = filter.apply(hop[i].toFloat())
                samples += HOP
                // Час — за відліками, а не за годинником: рівний, навіть коли обробка запізнюється.
                val at = samples * 1000 / RATE
                if (at < SETTLE_MS) continue // відлуння власного голосу
                var sum = 0f
                for (i in HOP until frame.size) sum += frame[i] * frame[i]
                val rms = sqrt(sum / HOP)
                val hz = if (rms > 0f) NotePitch.estimate(frame, RATE) else null
                // Раз на ~3 с — що чути (підібрати поріг, коли ноти не розпізнаються).
                loudest = maxOf(loudest, rms)
                if (hz != null) tones++
                clearest = minOf(clearest, NotePitch.lastClarity)
                if (samples / HOP % REPORT_FRAMES == 0L) {
                    Log.d(TAG, "чути: гучність до ${loudest.toInt()}, кадрів із тоном $tones з $REPORT_FRAMES, найчіткіший ${"%.2f".format(clearest)}")
                    loudest = 0f; tones = 0; clearest = 1f
                }
                val note = tracker.feed(hz, rms, startedAt + at) ?: continue
                Log.d(TAG, "нота ${"%.2f".format(note.midi)} (гучність ${rms.toInt()})")
                if (thread === me) onNote(note)
            }
        } catch (e: Exception) {
            Log.w(TAG, "запис перервано", e)
        } finally {
            rec.release()
        }
    }

    /** Кілька нот разом: кадр ~190 мс, крок ~46 мс. */
    private fun chords(rec: AudioRecord) {
        val me = Thread.currentThread()
        try {
            rec.startRecording()
            val startedAt = android.os.SystemClock.uptimeMillis()
            val tracker = ChordTracker()
            val filter = NoteFilter(RATE)
            val frame = FloatArray(ChordPitch.SIZE)
            val hop = ShortArray(HOP * 2)
            val keep = frame.size - hop.size
            var samples = 0L
            while (thread === me) {
                var read = 0
                while (read < hop.size) {
                    val n = rec.read(hop, read, hop.size - read)
                    if (n <= 0) return
                    read += n
                }
                System.arraycopy(frame, hop.size, frame, 0, keep)
                for (i in hop.indices) frame[keep + i] = filter.apply(hop[i].toFloat())
                samples += hop.size
                val at = samples * 1000 / RATE
                if (at < SETTLE_MS + 190) continue // відлуння власного голосу й неповний кадр
                var sum = 0f
                for (i in keep until frame.size) sum += frame[i] * frame[i]
                val rms = sqrt(sum / hop.size)
                val note = tracker.feed(ChordPitch.estimate(frame, RATE), rms, quietest(frame, keep), startedAt + at) ?: continue
                Log.d(TAG, "разом ${note.together.sorted()} (гучність ${rms.toInt()})")
                if (thread === me) onNote(note)
            }
        } catch (e: Exception) {
            Log.w(TAG, "запис перервано", e)
        } finally {
            rec.release()
        }
    }

    /** Дочекатися звільнення мікрофона (≤ кілька кадрів): далі його бере розпізнавач. */
    fun stop() {
        val t = thread ?: return
        thread = null
        if (t !== Thread.currentThread()) t.join(300)
    }

    private companion object {
        const val TAG = "NoteEar"
        const val RATE = 44_100
        const val HOP = 1024
        const val SETTLE_MS = 200
        const val REPORT_FRAMES = 128
    }
}
