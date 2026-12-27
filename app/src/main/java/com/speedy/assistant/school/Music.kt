package com.speedy.assistant.school

import kotlin.math.abs
import kotlin.math.floor

/**
 * Нота: [step] — сходинка на нотному стані (октава × 7 + 0..6, до першої октави — 28), [alter] — дієз (+1)
 * чи бемоль (−1), [beats] — тривалість у чвертях, [with] — ноти, що натискаються разом із цією (акорд чи
 * друга рука). Запис текстом: "C4:1", "F#4:0.5", "C4+E4+G4:2".
 */
data class MusicNote(val step: Int, val alter: Int = 0, val beats: Float = 1f, val with: List<MusicNote> = emptyList()) {
    /** Усі ноти, що звучать разом. */
    val all: List<MusicNote> get() = if (with.isEmpty()) listOf(this) else listOf(copy(with = emptyList())) + with
    val letter: Int get() = Math.floorMod(step, 7)
    val octave: Int get() = Math.floorDiv(step, 7)
    val midi: Int get() = 12 * (octave + 1) + SEMITONES[letter] + alter
    val black: Boolean get() = Math.floorMod(midi, 12) in BLACK

    /** "до", "фа-дієз"; разом — "до, мі і соль". */
    val ua: String get() = all.map { it.name }.let { if (it.size == 1) it[0] else it.dropLast(1).joinToString(", ") + " і " + it.last() }
    private val name: String get() = NAMES[letter] + when (alter) { 1 -> "-дієз"; -1 -> "-бемоль"; else -> "" }
    /** "F#4" — без тривалості. */
    val code: String get() = "CDEFGAB"[letter] + (when (alter) { 1 -> "#"; -1 -> "b"; else -> "" }) + octave

    override fun toString(): String =
        all.joinToString("+") { it.code } + ":" + (if (beats % 1f == 0f) beats.toInt().toString() else beats.toString())

    companion object {
        val NAMES = listOf("до", "ре", "мі", "фа", "соль", "ля", "сі")
        private val SEMITONES = intArrayOf(0, 2, 4, 5, 7, 9, 11)
        private val BLACK = setOf(1, 3, 6, 8, 10)
        val BEATS = setOf(0.5f, 1f, 1.5f, 2f, 3f, 4f)

        /** До першої октави. */
        const val MIDDLE_C = 28
        /** Синтезатор на 44 клавіші: від фа малої октави (F3) до до четвертої (C7). */
        const val LOWEST = 24
        const val HIGHEST = 49

        private val format = Regex("([A-Ga-g])([#b]?)([2-7])")

        /** "C4:1 D4 E4:2" → ноти; null — щось не так записано. */
        fun parse(text: String): List<MusicNote>? {
            val words = text.trim().split(' ', ',', '|', '\n').filter { it.isNotBlank() }
            return words.map { w ->
                val beats = if (':' in w) w.substringAfter(':').toFloatOrNull() ?: return null else 1f
                if (beats !in BEATS) return null
                val together = w.substringBefore(':').split('+').map { one ->
                    val m = format.matchEntire(one) ?: return null
                    MusicNote(m.groupValues[3].toInt() * 7 + "CDEFGAB".indexOf(m.groupValues[1].uppercase()),
                        when (m.groupValues[2]) { "#" -> 1; "b" -> -1; else -> 0 }, beats)
                }
                together.first().copy(with = together.drop(1))
            }
        }

        fun of(text: String): List<MusicNote> = requireNotNull(parse(text)) { "ноти: $text" }

        /** Ліва рука — басовий ключ: усе не вище до першої октави й щось нижче. */
        fun bass(notes: List<MusicNote>) = notes.flatMap { it.all }.let { n -> n.any { it.step < MIDDLE_C } && n.all { it.step <= MIDDLE_C } }

        /** Обидві руки: є ноти і нижче, і вище до першої октави — два нотні стани. */
        fun twoHands(notes: List<MusicNote>) = notes.flatMap { it.all }.let { n -> n.any { it.step < MIDDLE_C } && n.any { it.step > MIDDLE_C } }

        /**
         * Чи можна на слух розрізнити ноти, що звучать разом: октава, дуодецима тощо зливаються — верхня
         * нота збігається з обертоном нижньої.
         */
        fun separable(notes: List<MusicNote>): Boolean = notes.indices.all { i ->
            (i + 1 until notes.size).all { j -> abs(notes[i].midi - notes[j].midi).let { it >= 3 && it !in OVERTONES } }
        }
        private val OVERTONES = setOf(12, 19, 24, 28, 31, 34, 36, 38, 40, 43)
    }
}

/**
 * Почута (чи натиснута на екрані) нота: висота в півтонах MIDI з дробом і коли почалась; [together] — усе,
 * що звучить зараз (лише коли слухаємо кілька нот разом), [faint] — з них ледь чутні (може, лише призвуки).
 */
data class HeardNote(val midi: Float, val atMs: Long, val together: Set<Int> = emptySet(), val faint: Set<Int> = emptySet())

object MusicEar {
    /** Відстань між висотами в півтонах без урахування октави (0..6). */
    fun classDistance(a: Float, b: Float): Float {
        val d = (a - b) - 12f * floor((a - b) / 12f)
        return minOf(d, 12f - d)
    }

    /**
     * Та сама нота, у будь-якій октаві: на іграшковому синтезаторі октава залежить від тембру, а дитині
     * важливо знайти саме "до". Допуск — на неточний стрій (сусідній півтон однаково не пройде).
     */
    fun same(heard: HeardNote, note: MusicNote): Boolean = classDistance(heard.midi, note.midi.toFloat()) <= 0.6f

    enum class Match { RIGHT, WRONG, PARTIAL }

    /**
     * Кілька нот разом: [now] — що треба, [before] — попередні (ще можуть звучати). Лише частина потрібного —
     * не помилка: пальці рідко натискають одночасно, чекаємо решти.
     */
    fun together(heard: HeardNote, now: MusicNote, before: MusicNote?): Match {
        fun classes(n: MusicNote?) = n?.all.orEmpty().map { Math.floorMod(it.midi, 12) }.toSet()
        val sounds = heard.together.map { Math.floorMod(it, 12) }.toSet()
        val need = classes(now)
        // Ледь чутне зараховуємо, коли його чекали, але помилкою не вважаємо.
        val extra = (heard.together - heard.faint).map { Math.floorMod(it, 12) }.toSet() - need - classes(before)
        return when {
            sounds.containsAll(need) && extra.size <= (if (need.size > 1) 1 else 0) -> Match.RIGHT
            extra.isNotEmpty() -> Match.WRONG
            else -> Match.PARTIAL
        }
    }

    /**
     * Ритм за початками нот: темп дитина вибирає сама, важливі лише співвідношення довгих і коротких.
     * Остання нота не враховується (кінця не чути). Правильно — від 75 % проміжків.
     */
    fun rhythmOk(onsets: List<Long>, notes: List<MusicNote>): Boolean {
        if (onsets.size != notes.size) return false
        if (notes.size < 3) return true
        val gaps = onsets.zipWithNext { a, b -> (b - a).toFloat() }
        val beats = notes.dropLast(1).map { it.beats }
        // Темп — медіана "мс на чверть": одна запинка не зсуває всього.
        val unit = gaps.indices.map { gaps[it] / beats[it] }.sorted()[gaps.size / 2]
        if (unit <= 0f) return false
        val good = gaps.indices.count { abs(gaps[it] / (unit * beats[it]) - 1f) <= 0.4f }
        return good * 4 >= gaps.size * 3
    }
}

/** Крок уроку музики. */
data class MusicTask(
    val kind: Kind,
    /** Що сказати. */
    val say: String,
    val notes: List<MusicNote> = emptyList(),
    /** Підсвічувати потрібну клавішу одразу (інакше — лише коли не виходить). */
    val guide: Boolean = false,
    /** Підписувати ноти й клавіші. */
    val names: Boolean = false,
    /** Спершу Спіді грає сама. */
    val demo: Boolean = false,
    /** Зважати й на ритм. */
    val strict: Boolean = false,
    /** Долей у такті (риски й розмір на стані); 0 — не показувати. */
    val bar: Int = 0,
    val answers: List<String> = emptyList(),
    val explain: String = "",
) {
    /** Є ноти, які натискають разом. */
    val poly: Boolean get() = notes.any { it.with.isNotEmpty() }

    enum class Kind {
        /** Розповісти (з нотами на екрані й звуком, якщо demo). */
        TELL,
        /** Зіграти ноти (чи акорди) по черзі. */
        PLAY,
        /** Зіграти ритм на будь-якій клавіші. */
        RHYTHM,
        /** Питання: відповідь голосом; ноти — лише звук. */
        ASK,
    }
}

data class MusicPlan(val topic: String, val intro: String, val tasks: List<MusicTask>, val beatMs: Int = 700)

/** "Урок музики", "навчи грати на піаніно", "вчимо ноти" — але не "увімкни музику". */
object MusicCommands {
    private const val LESSON = "(?:урок\\p{L}*|заняття|вчимо|вчити|повчимо|повчи|навчи|навчити|вивч\\p{L}*|позаймаємось|позаймаємося|займемося)"
    private const val PIANO = "(?:синтезатор|піаніно|фортепіано|клавіш|роял)\\p{L}*"
    private val lesson = Regex(
        "$LESSON\\s+(?:\\p{L}+\\s+){0,3}?(?:музи[кц]\\p{L}*|сольфеджіо|нот(?:и|у|ам)?(?:\\s|$)|$PIANO)" +
            "|музичн\\p{L}*\\s+(?:урок|заняття)|нотн\\p{L}*\\s+грамот" +
            "|(?:грати|пограти|зіграти|граємо|пограємо|зіграємо|гри)\\s+на\\s+(?:\\p{L}+\\s+)?$PIANO")
    private val other = Regex("нагада|календар|будильник|ютуб|youtube|відео|знайди|історі")
    private val switchOn = Regex("(?:^|\\s)(?:увімкни|ввімкни|включи|постав)\\s+(?!урок)")
    private val progress = Regex("(?:прогрес|успіх)\\p{L}*\\s+(?:\\p{L}+\\s+){0,2}?(?:музи[кц]|$PIANO)" +
        "|(?:які|скільки)\\s+(?:мелоді|нот|пісень)\\p{L}*\\s+(?:я\\s+)?(?:вже\\s+)?(?:я\\s+)?(?:вивчи|знаю|вмію)")

    /** [t] — малими літерами, без розділових знаків. */
    fun isLesson(t: String): Boolean =
        lesson.containsMatchIn(t) && !other.containsMatchIn(t) && !switchOn.containsMatchIn(t) && !progress.containsMatchIn(t)

    fun isProgress(phrase: String): Boolean =
        progress.containsMatchIn(phrase.lowercase().replace(Regex("[,.!?]"), " ").replace(Regex("\\s+"), " ").trim())
}
