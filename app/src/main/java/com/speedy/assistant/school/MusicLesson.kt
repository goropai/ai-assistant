package com.speedy.assistant.school

import com.speedy.assistant.english.LessonIO
import org.json.JSONArray
import org.json.JSONObject

/** Екран із нотним станом і клавіатурою, звук Спіді й "вухо" для синтезатора. */
interface MusicDesk {
    /** [done] нот уже зіграно (наступна — поточна), [guide] — підсвітити її клавішу. */
    fun show(task: MusicTask, done: Int, guide: Boolean)
    /** Почута нота на екранній клавіатурі: зелена чи червона. */
    fun flash(note: HeardNote, right: Boolean)
    /** Зіграти самій; [visible] — підсвічувати ноти, поки грає. */
    suspend fun play(notes: List<MusicNote>, beatMs: Int, visible: Boolean)
    /** Слухати мікрофоном ([poly] — кілька нот разом); false — мікрофон зайнятий (тоді лише клавіші на екрані). */
    fun startEar(poly: Boolean): Boolean
    fun stopEar()
    /** Наступна нота (синтезатор чи клавіша на екрані); null — тиша [idleMs]. */
    suspend fun next(idleMs: Long): HeardNote?
    /** Прибрати ноти, лишити очі (питання на слух). */
    fun hide()
}

/** Розминка перед новим уроком: мелодія з пройденого й ноти, де помилялись. */
object MusicReview {
    /** Через урок — одна мелодія, кожен п'ятий урок — три; ноти з помилками — щоразу, коли є повторення. */
    fun tasks(level: Int, weak: List<String>, random: kotlin.random.Random): List<MusicTask> {
        val melodies = when { level < 3 -> 0; level % 5 == 0 -> 3; level % 2 == 1 -> 1; else -> 0 }
        if (melodies == 0) return emptyList()
        // Попередній урок свіжий — беремо давніші; після курсу — будь-який із нього.
        val passed = MusicCourse.LESSONS.take(level - 2)
        val notes = passed.flatMap { it.tasks }.flatMap { it.notes }.filter { it.with.isEmpty() }.map { it.copy(beats = 1f) }.distinct()
        val reading = weak.mapNotNull { w -> notes.filter { it.ua == w }.randomOrNull(random) }.take(2)
            .map { MusicTask(MusicTask.Kind.PLAY, "Пригадаймо ноту. Прочитай її й натисни.", listOf(it)) }
        val songs = passed.shuffled(random).mapNotNull { l ->
            l.tasks.filter { it.kind == MusicTask.Kind.PLAY && it.notes.size in 3..16 }.maxByOrNull { it.notes.size }
                ?.copy(say = "Пригадаймо урок «${l.topic}». Послухай і зіграй.", guide = false, names = true, demo = true, strict = false)
        }.take(melodies)
        return reading + songs
    }
}

/**
 * Урок музики (~5–10 хв): номер уроку = рівень учня. Спершу вбудований курс, далі — нові, дедалі складніші,
 * від моделі чи від самої Спіді. Перерваний урок (дотик, дитина пішла) наступного разу продовжується.
 */
class MusicLesson(
    private val io: LessonIO,
    private val desk: MusicDesk,
    private val progress: SchoolProgress,
    private val name: String,
    /** Новий урок від моделі; null — не вдалось чи немає інтернету. */
    private val generate: suspend (MusicSpec) -> MusicPlan?,
    private val now: () -> Long,
    private val random: kotlin.random.Random = kotlin.random.Random,
) {
    var result: String = ""
        private set

    private enum class Outcome { OK, WEAK, GONE, SKIP }

    private val mistakes = mutableListOf<String>()

    suspend fun run() {
        val level = progress.level(name, Subject.MUSIC)
        val draft = progress.draft(name, Subject.MUSIC)?.takeIf { it.optInt("level") == level }
        val saved = draft?.optJSONObject("plan")?.let { MusicPlanJson.read(it) }?.takeIf { draft.optInt("step") in 1 until it.tasks.size }
        var step = 0
        var score = 0
        var total = 0
        val plan: MusicPlan
        if (draft != null && saved != null) {
            plan = saved
            step = draft.optInt("step"); score = draft.optInt("score"); total = draft.optInt("total")
            draft.optJSONArray("mistakes")?.let { m -> (0 until m.length()).forEach { mistakes += m.getString(it) } }
            io.say("Продовжимо урок музики: ${plan.topic}.")
        } else {
            val fresh = MusicCourse.LESSONS.getOrNull(level - 1) ?: compose(level)
            plan = fresh.copy(tasks = MusicReview.tasks(level, progress.recentMistakes(name, Subject.MUSIC), random) + fresh.tasks)
            io.say("Урок музики: ${plan.topic}. ${plan.intro}")
            if (level == 1) io.say("Попроси дорослих поставити мене біля синтезатора й увімкнути звук піаніно, без ритму. " +
                "Немає синтезатора — грай на клавішах на екрані. Захочеш зупинитися — торкнись моїх очей.")
        }
        val planJson = MusicPlanJson.write(plan)
        try {
            while (step < plan.tasks.size) {
                when (perform(plan.tasks[step], plan.beatMs)) {
                    Outcome.OK -> { score++; total++ }
                    Outcome.WEAK -> total++
                    Outcome.SKIP -> {}
                    Outcome.GONE -> {
                        result = "${plan.topic}: перервали на кроці ${step + 1}"
                        return io.say("Зробимо перерву. Наступного разу продовжимо звідси!")
                    }
                }
                step++
                progress.saveDraft(name, Subject.MUSIC, JSONObject().put("level", level).put("step", step).put("score", score)
                    .put("total", total).put("mistakes", JSONArray(mistakes)).put("plan", planJson))
            }
        } finally {
            desk.stopEar()
            desk.hide()
        }
        // Найчастіші помилки — першими (зберігаються лише кілька).
        val weak = mistakes.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
        progress.saveDraft(name, Subject.MUSIC, null)
        val newLevel = progress.finish(name, Subject.MUSIC, plan.topic, score, total, weak, now())
        val parts = mutableListOf("Вийшло $score з $total!")
        parts += when {
            newLevel > level && newLevel == MusicCourse.LESSONS.size + 1 -> "Ти закінчуєш початковий курс! Далі я вигадуватиму нові мелодії, щоразу складніші."
            newLevel > level -> "Наступного разу — новий урок" + (MusicCourse.LESSONS.getOrNull(newLevel - 1)?.let { ": ${it.topic}." } ?: ", трохи складніший.")
            newLevel < level -> "Наступного разу пригадаємо попередній урок."
            level > MusicCourse.LESSONS.size -> "Наступного разу — ще одна мелодія такої ж складності."
            else -> "Наступного разу зіграємо це ще раз, і вийде краще."
        }
        result = "${plan.topic}: " + parts.joinToString(" ")
        if (score * 2 >= total) io.cheer()
        io.say(parts.joinToString(" "))
    }

    private suspend fun compose(level: Int): MusicPlan {
        val spec = MusicSpec(level - MusicCourse.LESSONS.size)
        io.say("Вигадую для тебе нову мелодію…")
        return generate(spec) ?: MusicGenerator.local(spec, progress.recentMistakes(name, Subject.MUSIC), random)
    }

    private suspend fun perform(task: MusicTask, beatMs: Int): Outcome = when (task.kind) {
        MusicTask.Kind.TELL -> {
            desk.show(task, 0, task.guide)
            io.say(task.say)
            if (task.demo) desk.play(task.notes, beatMs, visible = true)
            Outcome.SKIP
        }
        MusicTask.Kind.ASK -> ask(task, beatMs)
        MusicTask.Kind.PLAY, MusicTask.Kind.RHYTHM -> practice(task, beatMs)
    }

    /** Дві спроби: після невдалої — ще раз приклад і підсвічені клавіші. */
    private suspend fun practice(task: MusicTask, beatMs: Int): Outcome {
        desk.show(task, 0, task.guide)
        io.say(task.say)
        if (task.demo) {
            desk.play(task.notes, beatMs, visible = true)
            desk.show(task, 0, task.guide)
            io.say("Тепер ти!")
        }
        val first = attempt(task, task.guide)
        if (first == Attempt.GONE) return Outcome.GONE
        if (first == Attempt.UNHEARD) return unheard()
        if (first != Attempt.OK) {
            io.oops()
            io.say(if (first == Attempt.RHYTHM && task.kind == MusicTask.Kind.RHYTHM) "Послухай ще раз, де довгі звуки, а де короткі." else if (first == Attempt.RHYTHM) "Ноти правильні! А тепер послухай, де довгі, а де короткі, і спробуй ще." else "Майже! Послухай і спробуй ще раз.")
            desk.show(task, 0, true)
            desk.play(task.notes, beatMs, visible = true)
            when (attempt(task, true)) {
                Attempt.GONE -> return Outcome.GONE
                Attempt.UNHEARD -> return unheard()
                Attempt.OK -> {}
                else -> {
                    io.say("Уже краще! Ще потренуємось.")
                    return Outcome.WEAK
                }
            }
        }
        io.cheer()
        io.say(listOf("Чудово!", "Молодець!", "Гарно звучить!", "Супер!", "Так!").random(random))
        return Outcome.OK
    }

    /** Не помилка дитини: прості іграшкові синтезатори не грають кількох нот разом. */
    private suspend fun unheard(): Outcome {
        io.say("Чую лише частину нот. Мабуть, цей синтезатор не вміє грати їх разом. Нічого, йдемо далі!")
        return Outcome.SKIP
    }

    private enum class Attempt { OK, NOTES, RHYTHM, GONE, UNHEARD }

    private suspend fun attempt(task: MusicTask, guided: Boolean): Attempt {
        val notes = task.notes
        val anyKey = task.kind == MusicTask.Kind.RHYTHM
        val onsets = mutableListOf<Long>()
        var guide = guided && !anyKey
        var wrong = 0
        var wrongHere = 0
        var silences = 0
        var partial = false
        desk.startEar(task.poly)
        try {
            while (onsets.size < notes.size) {
                val i = onsets.size
                desk.show(task, i, guide)
                val heard = desk.next(IDLE_MS)
                if (heard == null) {
                    if (++silences >= 2 && partial) return Attempt.UNHEARD
                    if (silences >= 3) return Attempt.GONE
                    if (anyKey && i > 0) return Attempt.RHYTHM // відстукали менше, ніж треба
                    guide = !anyKey
                    desk.stopEar()
                    io.say(if (anyKey) "Натискай будь-яку клавішу." else if (notes[i].with.isNotEmpty()) "Натисни разом: ${notes[i].ua}. Я підсвітила клавіші."
                        else "Шукай ноту ${notes[i].ua} — я підсвітила клавішу.")
                    desk.startEar(task.poly)
                    continue
                }
                val match = when {
                    anyKey -> MusicEar.Match.RIGHT
                    task.poly -> MusicEar.together(heard, notes[i], notes.getOrNull(i - 1))
                    MusicEar.same(heard, notes[i]) -> MusicEar.Match.RIGHT
                    // Попередня ще звучить чи натиснута двічі — не помилка.
                    i > 0 && MusicEar.same(heard, notes[i - 1]) -> MusicEar.Match.PARTIAL
                    else -> MusicEar.Match.WRONG
                }
                if (match == MusicEar.Match.PARTIAL) {
                    if (notes[i].with.isNotEmpty()) partial = true else silences = 0
                    continue
                }
                silences = 0
                partial = false
                if (match == MusicEar.Match.RIGHT) {
                    desk.flash(heard, true)
                    onsets += heard.atMs
                    if (wrongHere > 0 && !guided) guide = false
                    wrongHere = 0
                } else {
                    desk.flash(heard, false)
                    wrong++
                    if (wrongHere++ == 0) mistakes += notes[i].all.map { it.ua }
                    if (wrongHere >= 2) guide = true
                }
            }
        } finally {
            desk.stopEar()
        }
        desk.show(task, notes.size, false)
        return when {
            wrong > maxOf(1, notes.size / 4) -> Attempt.NOTES
            task.strict && !MusicEar.rhythmOk(onsets, notes) -> Attempt.RHYTHM
            else -> Attempt.OK
        }
    }

    private suspend fun ask(task: MusicTask, beatMs: Int): Outcome {
        desk.hide()
        var silent = true
        repeat(2) { n ->
            io.say(if (n == 0) task.say else "Послухай ще раз. ${task.say.removePrefix("Послухай. ")}")
            desk.play(task.notes, beatMs, visible = false)
            val heard = io.listen(false) ?: return@repeat
            silent = false
            if (heard.texts.any { h -> STOP_WORDS.any { it in h.lowercase() } }) return Outcome.GONE
            if (Numbers.matches(heard.texts, task.answers)) {
                io.cheer()
                io.say("Правильно!")
                return Outcome.OK
            }
        }
        io.say(task.explain)
        // Не розчула (немає інтернету, тихо сказали) — не помилка дитини.
        return if (silent) Outcome.SKIP else Outcome.WEAK
    }

    companion object {
        const val IDLE_MS = 12_000L
        private val STOP_WORDS = listOf("досить", "стоп", "закінч", "вистачить")

        /** "Який мій прогрес у музиці?" */
        fun describe(progress: SchoolProgress, name: String): String {
            val level = progress.level(name, Subject.MUSIC)
            val topics = progress.topics(name, Subject.MUSIC)
            if (topics.isEmpty() && progress.draft(name, Subject.MUSIC) == null) return "Ми ще не займались музикою. Скажи «проведи урок музики»!"
            val course = MusicCourse.LESSONS.size
            return listOfNotNull(
                if (level > course) "Початковий курс музики пройдено, і нових мелодій понад нього — ${level - course - 1}."
                else "Пройдено уроків музики: ${level - 1} з $course.",
                MusicCourse.LESSONS.getOrNull(level - 1)?.let { "Наступний — ${it.topic}." },
                progress.recentMistakes(name, Subject.MUSIC).take(3).takeIf { it.isNotEmpty() }?.let { "Варто повторити ноти: ${it.joinToString(", ")}." },
            ).joinToString(" ")
        }
    }
}
