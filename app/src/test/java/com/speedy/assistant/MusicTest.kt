package com.speedy.assistant

import com.speedy.assistant.english.Heard
import com.speedy.assistant.english.LessonIO
import com.speedy.assistant.school.HeardNote
import com.speedy.assistant.school.MusicCommands
import com.speedy.assistant.school.MusicCourse
import com.speedy.assistant.school.MusicDesk
import com.speedy.assistant.school.MusicEar
import com.speedy.assistant.school.MusicGenerator
import com.speedy.assistant.school.MusicLesson
import com.speedy.assistant.school.MusicNote
import com.speedy.assistant.school.MusicPlanJson
import com.speedy.assistant.school.MusicReview
import com.speedy.assistant.school.MusicSpec
import com.speedy.assistant.school.MusicTask
import com.speedy.assistant.school.SchoolCommands
import com.speedy.assistant.school.SchoolProgress
import com.speedy.assistant.school.Subject
import com.speedy.assistant.voice.ChordPitch
import com.speedy.assistant.voice.ChordTracker
import com.speedy.assistant.voice.NoteFilter
import com.speedy.assistant.voice.NotePitch
import com.speedy.assistant.voice.NotePlayer
import com.speedy.assistant.voice.NoteTracker
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.random.Random

class MusicTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test
    fun commands() {
        listOf("проведи урок музики", "Спіді, давай урок музики", "навчи Ліну грати на піаніно", "вчимо ноти", "хочу грати на синтезаторі",
            "музичний урок", "нотна грамота", "позаймаємось музикою", "урок гри на фортепіано").forEach { assertEquals(it, Subject.MUSIC, SchoolCommands.parse(it)) }
        listOf("увімкни музику", "постав музику", "давай музику", "увімкни гру на піаніно", "нагадай про урок музики", "знайди на ютубі урок музики",
            "запиши нотатку", "що таке музика", "мій прогрес у музиці", "включи музику для заняття").forEach { assertNull(it, SchoolCommands.parse(it)) }
        assertEquals(Subject.HISTORY, SchoolCommands.parse("урок історії"))
        assertEquals(Subject.MATH, SchoolCommands.parse("урок математики"))
        listOf("який мій прогрес у музиці?", "прогрес Ліни в музиці", "які мелодії я вже вивчила").forEach { assertTrue(it, MusicCommands.isProgress(it)) }
        assertFalse(MusicCommands.isProgress("мій прогрес в англійській"))
    }

    @Test
    fun notes() {
        val (c, fis, b) = MusicNote.of("C4 F#4:0.5 Bb3:2")
        assertEquals(60, c.midi); assertEquals(66, fis.midi); assertEquals(58, b.midi)
        assertEquals(listOf("до", "фа-дієз", "сі-бемоль"), listOf(c.ua, fis.ua, b.ua))
        assertEquals("F#4:0.5", fis.toString())
        assertEquals(53, MusicNote(MusicNote.LOWEST).midi); assertEquals(96, MusicNote(MusicNote.HIGHEST).midi)
        assertNull(MusicNote.parse("C4 H4")); assertNull(MusicNote.parse("C4:0.7"))
        // Будь-яка октава, трохи розладнаний синтезатор — так; сусідня клавіша — ні.
        assertTrue(MusicEar.same(HeardNote(72.3f, 0), c)); assertTrue(MusicEar.same(HeardNote(47.6f, 0), c))
        assertFalse(MusicEar.same(HeardNote(61f, 0), c)); assertFalse(MusicEar.same(HeardNote(59f, 0), c))
    }

    @Test
    fun rhythmByProportions() {
        val n = MusicNote.of("C4 C4 C4:2 C4 C4")
        assertTrue(MusicEar.rhythmOk(listOf(0, 500, 1000, 2000, 2500), n))
        assertTrue(MusicEar.rhythmOk(listOf(0, 1100, 2000, 4100, 5000), n)) // повільніше й не ідеально
        assertFalse(MusicEar.rhythmOk(listOf(0, 1000, 1500, 2000, 3000), n))
        assertFalse(MusicEar.rhythmOk(listOf(0, 500, 1000, 1500), n))
    }

    /** Справжній ланцюжок "звук → висота → ноти" на синтезованому тоні, увесь діапазон синтезатора. */
    private fun hear(raw: ShortArray): List<HeardNote> {
        val filter = NoteFilter(NotePlayer.RATE)
        val pcm = FloatArray(raw.size) { filter.apply(raw[it].toFloat()) }
        val tracker = NoteTracker()
        val out = mutableListOf<HeardNote>()
        var i = 0
        // 22 кГц: кадр 1024, крок 512 — ті самі ~23 мс, що й у NoteEar.
        while (i + 1024 <= pcm.size) {
            val frame = pcm.copyOfRange(i, i + 1024)
            val rms = kotlin.math.sqrt(frame.sumOf { (it * it).toDouble() } / frame.size).toFloat()
            tracker.feed(NotePitch.estimate(frame, NotePlayer.RATE), rms, i * 1000L / NotePlayer.RATE)?.let { out += it }
            i += 512
        }
        return out
    }

    @Test
    fun hearsEveryKey() {
        for (midi in 53..96) {
            val heard = hear(NotePlayer.synth(midi, 700))
            assertEquals("клавіша $midi: $heard", 1, heard.size)
            assertTrue("клавіша $midi: $heard", MusicEar.classDistance(heard[0].midi, midi.toFloat()) < 0.3f)
        }
    }

    @Test
    fun hearsMelodyWithRepeats() {
        val melody = MusicNote.of("E4 E4 E4:2 E4 G4 C4 D4 E4:2 C5 B4:0.5 C5:0.5 A4")
        val pcm = melody.flatMap { NotePlayer.synth(it.midi, (it.beats * 500).toInt()).toList() }.toShortArray()
        val heard = hear(pcm)
        assertEquals(heard.toString(), melody.size, heard.size)
        assertTrue(melody.indices.all { MusicEar.same(heard[it], melody[it]) })
        assertTrue(MusicEar.rhythmOk(heard.map { it.atMs }, melody))
    }

    /** Тихий синтезатор у кімнаті з гулом (60 Гц і нижче) і шумом мікрофона, гучнішими за нього. */
    @Test
    fun hearsQuietNoteOverRumble() {
        val r = Random(2)
        for (midi in 60..84) {
            val tone = NotePlayer.synth(midi, 600)
            val pcm = ShortArray(tone.size) { i ->
                val t = i.toDouble() / NotePlayer.RATE
                (tone[i] * 0.04 + 400 * kotlin.math.sin(2 * Math.PI * 60 * t) + 300 * kotlin.math.sin(2 * Math.PI * 37 * t) + r.nextInt(-120, 120)).toInt().toShort()
            }
            val heard = hear(pcm)
            assertTrue("клавіша $midi: $heard", heard.isNotEmpty() && heard.all { MusicEar.classDistance(it.midi, midi.toFloat()) < 0.4f })
        }
    }

    @Test
    fun noiseIsNotNote() {
        val r = Random(1)
        assertEquals(emptyList<HeardNote>(), hear(ShortArray(22050) { r.nextInt(-3000, 3000).toShort() }))
        assertEquals(emptyList<HeardNote>(), hear(ShortArray(22050)))
    }

    /** Ланцюжок для кількох нот: 44.1 кГц, кадр 8192, крок 2048 — як у NoteEar. Тембри різні, з гулом і шумом. */
    private fun hearTogether(notes: List<MusicNote>, timbre: List<Double>, smallSpeaker: Boolean = false, beatMs: Int = 700): List<HeardNote> {
        val rate = 44_100
        val r = Random(5)
        val raw = FloatArray(rate / 4).toList() + notes.flatMap { n ->
            val size = (n.beats * beatMs * rate / 1000).toInt()
            (0 until size).map { i ->
                val t = i.toDouble() / rate
                val env = minOf(1.0, i / 300.0, (size - i) / 900.0) * Math.exp(-1.5 * t)
                (n.all.sumOf { one ->
                    val f = 440 * Math.pow(2.0, (one.midi - 69) / 12.0)
                    timbre.withIndex().sumOf { (h, a) -> a * (if (smallSpeaker) minOf(1.0, Math.pow(f * (h + 1) / 450, 1.5)) else 1.0) * Math.sin(2 * Math.PI * f * (h + 1) * t + h) }
                } * 600 * env).toFloat()
            }
        }
        val filter = NoteFilter(rate)
        val pcm = FloatArray(raw.size) { filter.apply(raw[it] + 200 * Math.sin(2 * Math.PI * 50 * it / rate).toFloat() + r.nextInt(-40, 40)) }
        val tracker = ChordTracker()
        return (0..pcm.size - 8192 step 2048).mapNotNull { i ->
            val frame = pcm.copyOfRange(i, i + 8192)
            val rms = kotlin.math.sqrt(frame.drop(6144).sumOf { (it * it).toDouble() } / 2048).toFloat()
            tracker.feed(ChordPitch.estimate(frame, rate), rms, com.speedy.assistant.voice.quietest(frame, 6144), i * 1000L / rate)
        }
    }

    private val timbres = listOf(listOf(1.0, 0.5, 0.25, 0.1), listOf(1.0, 0.8, 0.6, 0.4, 0.3, 0.2), listOf(1.0, 0.0, 0.33, 0.0, 0.2), listOf(0.5, 1.0, 0.5, 0.3))

    /** Скільки кроків пройдено, якщо це почула Спіді; −1 — почула помилку. */
    private fun follow(heard: List<HeardNote>, notes: List<MusicNote>): Int {
        var i = 0
        for (h in heard) {
            if (i == notes.size) break
            when (MusicEar.together(h, notes[i], notes.getOrNull(i - 1))) {
                MusicEar.Match.RIGHT -> i++
                MusicEar.Match.WRONG -> return -1
                MusicEar.Match.PARTIAL -> {}
            }
        }
        return i
    }

    @Test
    fun hearsChordsAndBothHands() {
        val songs = MusicCourse.LESSONS.flatMap { it.tasks }.filter { it.poly && it.kind == MusicTask.Kind.PLAY }.distinctBy { it.notes }
        assertTrue(songs.size >= 15)
        for (timbre in timbres) for (t in songs) {
            val small = timbre == timbres[0] // маленький динамік: низькі ноти тихі
            val heard = hearTogether(t.notes, timbre, small)
            assertEquals("$timbre ${t.notes}: $heard", t.notes.size, follow(heard, t.notes))
        }
    }

    @Test
    fun oneNoteOrWrongChordIsNotAccepted() {
        val chord = MusicNote.of("C4+E4+G4:2")
        for (timbre in timbres) {
            for (part in listOf("C4:2", "E4:2", "G4:2", "C4+E4:2", "C4+G4:2")) assertEquals("$timbre $part", 0, follow(hearTogether(MusicNote.of(part), timbre), chord))
            for (wrong in listOf("C4+F4+A4:2", "D4+F4+A4:2", "C4+F4+G4:2")) assertEquals("$timbre $wrong", -1, follow(hearTogether(MusicNote.of(wrong), timbre), chord))
        }
    }

    @Test
    fun reviewOfPassedLessons() {
        val counts = (1..30).map { MusicReview.tasks(it, listOf("мі"), Random(it)).count { t -> t.notes.size > 1 } }
        assertEquals(listOf(0, 0, 1, 0, 3, 0, 1, 0, 1, 3), counts.take(10))
        assertTrue(counts.drop(20).any { it > 0 }) // і після курсу
        for (level in 3..30) repeat(5) { seed ->
            val tasks = MusicReview.tasks(level, listOf("мі"), Random(seed))
            val passed = MusicCourse.LESSONS.take(level - 1).flatMap { it.tasks }.map { it.notes }
            tasks.filter { it.notes.size > 1 }.forEach { assertTrue(it.notes in passed) }
            if (level >= 4 && tasks.isNotEmpty()) assertEquals("мі", tasks.first().notes.single().ua)
        }
    }

    @Test
    fun chordNotation() {
        val c = MusicNote.of("C4+E4+G4:2").single()
        assertEquals("C4+E4+G4:2", c.toString()); assertEquals("до, мі і соль", c.ua)
        assertTrue(MusicNote.separable(c.all))
        assertFalse(MusicNote.separable(MusicNote.of("F3+C5").single().all)) // верхня — обертон нижньої
        assertTrue(MusicNote.twoHands(MusicNote.of("G3+E4"))); assertFalse(MusicNote.twoHands(MusicNote.of("G3 C4")))
    }

    /** Синтезатор грає лише одну ноту за раз — урок однаково можна пройти. */
    @Test
    fun monophonicSynthDoesNotBlock() {
        val p = SchoolProgress(null)
        val level = MusicCourse.LESSONS.indexOfFirst { l -> l.tasks.any { it.poly } } + 1
        repeat(level - 1) { lesson(p, Desk { t, i -> t.notes[i].midi.toFloat() }) }
        assertEquals(level, p.level("Ліна", Subject.MUSIC))
        val base = Desk { _, _ -> null }
        var pressed = false
        val mono = object : MusicDesk by base {
            override suspend fun next(idleMs: Long): HeardNote? {
                pressed = !pressed
                val n = base.task.notes[base.done]
                return if (pressed) HeardNote(n.midi.toFloat(), 0, setOf(n.midi)) else null
            }
        }
        val io = Io()
        runBlocking { MusicLesson(io, mono, p, "Ліна", generate = { null }, now = { 1L }).run() }
        assertTrue(io.said.toString(), io.said.any { "не вміє грати їх разом" in it })
        assertFalse(io.said.any { "Зробимо перерву" in it })
    }

    @Test
    fun courseIsPlayable() {
        assertTrue(MusicCourse.LESSONS.size >= 15)
        MusicCourse.LESSONS.forEach { l ->
            assertTrue(l.topic, l.tasks.count { it.kind == MusicTask.Kind.PLAY } >= 1)
            l.tasks.forEach { t ->
                assertTrue("${l.topic}: ${t.say}", t.notes.flatMap { it.all }.all { it.step in MusicNote.LOWEST..MusicNote.HIGHEST })
                assertTrue("${l.topic}: ${t.notes}", t.notes.all { MusicNote.separable(it.all) })
                if (t.kind == MusicTask.Kind.ASK) assertTrue(t.answers.isNotEmpty() && t.explain.isNotBlank())
                // Повні такти — інакше риски стали б посеред ноти.
                if (t.bar > 0) {
                    var sum = 0f
                    t.notes.forEach { n -> assertTrue("${l.topic}: ${t.notes}", sum % t.bar + n.beats <= t.bar); sum += n.beats }
                }
            }
            assertEquals(l, MusicPlanJson.read(org.json.JSONObject(MusicPlanJson.write(l).toString())))
        }
    }

    @Test
    fun localLessonsGrow() {
        for (k in 1..80) repeat(5) { seed ->
            val spec = MusicSpec(k)
            val plan = MusicGenerator.local(spec, listOf("фа"), Random(seed))
            assertTrue(plan.tasks.flatMap { it.notes }.filter { it.step != MusicNote.MIDDLE_C }.all(spec::allows))
            val whole = plan.tasks.last().notes
            assertEquals("до", whole.last().all.first().ua)
            assertEquals(0f, whole.map { it.beats }.sum() % 4f)
            assertEquals("фа", plan.tasks.first().notes.single().ua.substringBefore('-'))
        }
        fun together(k: Int) = (0..9).maxOf { s -> MusicGenerator.local(MusicSpec(k), emptyList(), Random(s)).tasks.last().notes.maxOf { it.all.size } }
        assertEquals(listOf(1, 2, 3), listOf(together(2), together(5), together(12)))
        assertTrue((0..9).any { MusicNote.twoHands(MusicGenerator.local(MusicSpec(10), emptyList(), Random(it)).tasks.last().notes) })
        fun size(k: Int) = (0..20).sumOf { MusicGenerator.local(MusicSpec(k), emptyList(), Random(it)).tasks.last().notes.size }
        assertTrue(size(1) < size(8) && size(8) < size(20))
    }

    @Test
    fun modelLessonChecked() {
        val spec = MusicSpec(1)
        fun plan(notes: String) = """{"topic":"Вечірня пісенька","intro":"Граймо!","tasks":[
            {"kind":"tell","say":"Слухай.","notes":"C4 D4"},{"kind":"play","say":"Прочитай.","notes":"E4"},
            {"kind":"rhythm","say":"Ритм.","notes":"C4 C4 C4:2"},{"kind":"play","say":"Початок.","notes":"$notes"},
            {"kind":"play","say":"Усе.","notes":"C4 D4 E4 F4 E4 D4 C4:2"}]}"""
        val ok = MusicGenerator.parse("```json\n${plan("C4 D4 E4:2")}\n```", spec)
        assertNotNull(ok)
        assertTrue(ok!!.tasks[3].demo)
        assertNull(MusicGenerator.parse(plan("C4 F#4 E4:2"), spec)) // дієзи ще зарано
        assertNull(MusicGenerator.parse(plan("C4 C7 E4:2"), spec)) // зависоко
        assertNull(MusicGenerator.parse(plan("до ре мі"), spec))
        assertNull(MusicGenerator.parse("не вийшло", spec))
        assertTrue(MusicGenerator.prompt(MusicSpec(7), "дитина", emptyList(), listOf("фа")).contains("F#, Bb"))
    }

    private class Io : LessonIO {
        val said = mutableListOf<String>()
        override suspend fun say(uk: String) { said += uk }
        override suspend fun sayEnglish(en: String) {}
        override suspend fun listen(english: Boolean): Heard? = Heard(listOf("високий", "низький", "другий", "веселий", "сумний"), 1f)
        override suspend fun cheer() {}
        override suspend fun oops() {}
    }

    /** Учень: [answer] — що натисне замість потрібної ноти (null — мовчить). */
    private class Desk(val answer: (task: MusicTask, i: Int) -> Float?) : MusicDesk {
        lateinit var task: MusicTask
        var done = 0
        var clock = 0L
        var open = false
        override fun show(task: MusicTask, done: Int, guide: Boolean) { this.task = task; this.done = done }
        override fun flash(note: HeardNote, right: Boolean) {}
        override suspend fun play(notes: List<MusicNote>, beatMs: Int, visible: Boolean) { check(!open) { "приклад під час слухання" } }
        override fun startEar(poly: Boolean): Boolean { open = true; return true }
        override fun stopEar() { open = false }
        override suspend fun next(idleMs: Long): HeardNote? {
            val midi = answer(task, done) ?: return null
            val at = clock
            clock += (task.notes[done].beats * 600).toLong()
            val note = task.notes[done]
            return HeardNote(midi, at, if (midi == note.midi.toFloat()) note.all.map { it.midi }.toSet() else setOf(midi.toInt()))
        }
        override fun hide() {}
    }

    private fun lesson(p: SchoolProgress, desk: Desk, io: Io = Io()) = runBlocking {
        MusicLesson(io, desk, p, "Ліна", generate = { null }, now = { 1L }, random = Random(3)).run()
        io.said
    }

    @Test
    fun goodPlayerGoesThroughCourseAndBeyond() {
        val file = tmp.newFile("school.json").also { it.delete() }
        repeat(MusicCourse.LESSONS.size + 5) { n ->
            val p = SchoolProgress(file) // щоразу з файлу — прогрес зберігається
            assertEquals(n + 1, p.level("Ліна", Subject.MUSIC))
            lesson(p, Desk { t, i -> t.notes[i].midi.toFloat() })
        }
        val p = SchoolProgress(file)
        assertEquals(MusicCourse.LESSONS.size + 6, p.level("Ліна", Subject.MUSIC))
        assertTrue(MusicLesson.describe(p, "Ліна").contains("понад нього — 5"))
        assertTrue(MusicLesson.describe(p, "Тарас").contains("ще не займались"))
    }

    @Test
    fun abandonedLessonContinues() {
        val file = tmp.newFile("school2.json").also { it.delete() }
        var played = 0
        // Дві ноти — і пішла.
        val first = lesson(SchoolProgress(file), Desk { t, i -> if (played++ < 2) t.notes[i].midi.toFloat() else null })
        assertTrue(first.last().contains("продовжимо"))
        val p = SchoolProgress(file)
        assertEquals(1, p.level("Ліна", Subject.MUSIC))
        val again = lesson(p, Desk { t, i -> t.notes[i].midi.toFloat() })
        assertTrue(again.first(), again.first().startsWith("Продовжимо"))
        assertEquals(2, p.level("Ліна", Subject.MUSIC))
        assertNull(p.draft("Ліна", Subject.MUSIC))
    }

    @Test
    fun mistakesRemembered() {
        val p = SchoolProgress(null)
        repeat(2) { lesson(p, Desk { t, i -> t.notes[i].midi.toFloat() }) }
        // Замість мі тричі поспіль натискає фа, потім — правильно.
        var tries = 0
        lesson(p, Desk { t, i -> if (t.notes[i].letter == 2 && tries++ % 4 != 3) 65f else t.notes[i].midi.toFloat() })
        assertEquals("мі", p.recentMistakes("Ліна", Subject.MUSIC).first())
    }
}
