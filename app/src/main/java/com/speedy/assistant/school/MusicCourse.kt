package com.speedy.assistant.school

import com.speedy.assistant.school.MusicTask.Kind
import org.json.JSONArray
import org.json.JSONObject
import kotlin.random.Random

/**
 * Вбудований курс (без моделі й інтернету) для дитини від ~5 років: клавіші → нотний стан → тривалості →
 * мелодії → гама → восьмі → такт → дієзи й бемолі → басовий ключ → акорди → дві руки разом. Рівень учня = номер уроку.
 */
object MusicCourse {
    private fun tell(say: String, notes: String = "", names: Boolean = true, demo: Boolean = false, bar: Int = 0) =
        MusicTask(Kind.TELL, say, MusicNote.of(notes), guide = notes.isNotEmpty(), names = names, demo = demo, bar = bar)
    private fun find(say: String, note: String, guide: Boolean = false, names: Boolean = false) =
        MusicTask(Kind.PLAY, say, MusicNote.of(note), guide = guide, names = names)
    private fun song(say: String, notes: String, guide: Boolean = false, names: Boolean = false, demo: Boolean = true, strict: Boolean = false, bar: Int = 0) =
        MusicTask(Kind.PLAY, say, MusicNote.of(notes), guide = guide, names = names, demo = demo, strict = strict, bar = bar)
    private fun rhythm(say: String, notes: String) = MusicTask(Kind.RHYTHM, say, MusicNote.of(notes), demo = true, strict = true)
    private fun ask(say: String, notes: String, answers: List<String>, explain: String) =
        MusicTask(Kind.ASK, say, MusicNote.of(notes), answers = answers, explain = explain)

    private val HIGH = listOf("високий", "високо", "висока", "високі", "тоненький", "тонкий")
    private val LOW = listOf("низький", "низько", "низька", "низькі", "товстий", "грубий")

    private const val LAMB_A = "E4 D4 C4 D4 E4 E4 E4:2"
    private const val LAMB_B = "D4 D4 D4:2 E4 G4 G4:2"
    private const val JINGLE_A = "E4 E4 E4:2 E4 E4 E4:2"
    private const val JINGLE_B = "E4 G4 C4 D4 E4:4"
    private const val ODE_A = "E4 E4 F4 G4 G4 F4 E4 D4 C4 C4 D4 E4 E4:1.5 D4:0.5 D4:2"
    private const val ODE_B = "E4 E4 F4 G4 G4 F4 E4 D4 C4 C4 D4 E4 D4:1.5 C4:0.5 C4:2"
    private const val STAR_A = "C4 C4 G4 G4 A4 A4 G4:2"
    private const val STAR_B = "F4 F4 E4 E4 D4 D4 C4:2"
    private const val SHCHEDRYK = "C5 B4:0.5 C5:0.5 A4"
    private const val JACOB = "C4 D4 E4 C4 C4 D4 E4 C4"
    private const val JACOB_B = "E4 F4 G4:2 E4 F4 G4:2"
    private const val JACOB_C = "G4:0.5 A4:0.5 G4:0.5 F4:0.5 E4 C4"
    private const val ELISE = "E5:0.5 D#5:0.5 E5:0.5 D#5:0.5 E5:0.5 B4:0.5 D5:0.5 C5:0.5 A4:2"

    private val HAPPY = listOf("веселий", "весело", "весела", "радісний", "радісно", "щасливий")
    private val SAD = listOf("сумний", "сумно", "сумна", "сумне", "грустний")
    private const val CHORDS = "C4+E4+G4:2 F4+A4+C5:2 G4+B4+D5:2 C4+E4+G4:2"
    private const val ODE_TWO_A = "G3+E4 E4 F4 G4 C4+G4 F4 E4 D4"
    private const val ODE_TWO_B = "A3+C4 C4 D4 E4 G3+D4:1.5 C4:0.5 G3+C4:2"
    private const val JINGLE_TWO = "G3+E4 E4 E4:2 G3+E4 E4 E4:2 E4 G4 C4 D4 G3+E4:4"

    val LESSONS: List<MusicPlan> = listOf(
        MusicPlan("Знайомство з клавішами і нота до", "Сьогодні познайомимося з клавішами!", listOf(
            tell("Клавіші ліворуч звучать низько, як ведмідь. Праворуч — високо, як пташка."),
            ask("Послухай. Це високий звук чи низький?", "C6:2", HIGH, "Це високий звук, як у пташки."),
            ask("А цей — високий чи низький?", "G3:2", LOW, "Це низький звук, як у ведмедя."),
            tell("Чорні клавіші живуть по дві і по три. Біла клавіша ліворуч від двох чорних — це нота до.", "C4:2", demo = true),
            find("Знайди дві чорні клавіші й натисни до, ліворуч від них.", "C4", guide = true, names = true),
            find("Є ще одна нота до! Знайди інші дві чорні й натисни до біля них.", "C5", names = true),
            song("Зіграй до три рази.", "C4 C4 C4", guide = true, names = true, demo = false),
        )),
        MusicPlan("Ноти до, ре, мі", "Сьогодні в ноти до з'являться сусіди!", listOf(
            tell("Поруч із до живуть ре та мі. Послухай: до, ре, мі.", "C4 D4 E4", demo = true),
            find("Натисни ре — вона між двома чорними клавішами.", "D4", guide = true, names = true),
            find("Натисни мі — вона праворуч від двох чорних.", "E4", guide = true, names = true),
            song("Крокуємо вгору: до, ре, мі. До — великим пальцем, ре — вказівним, мі — середнім.", "C4 D4 E4", guide = true, names = true),
            song("А тепер униз: мі, ре, до.", "E4 D4 C4", names = true),
            find("А де живе ре? Знайди без підказки.", "D4"),
        )),
        MusicPlan("Нотний стан", "Сьогодні дізнаємось, де ноти живуть на папері!", listOf(
            tell("Це нотний стан — п'ять лінійок, як будиночок із поверхами. Завиток ліворуч — скрипковий ключ, він відчиняє будиночок.", "G4:2", names = false),
            tell("Нота до живе під будиночком, на своїй маленькій лінійці.", "C4:2", demo = true),
            tell("Ре висить під найнижчою лінійкою, а мі сидить просто на ній.", "D4:2 E4:2", demo = true),
            find("Подивись на ноту. Знайди її на клавішах.", "C4"),
            find("А це яка нота? Натисни її.", "E4"),
            find("І ще одна.", "D4"),
            song("Прочитай і зіграй три ноти.", "C4 D4 E4", demo = false),
        )),
        MusicPlan("Довгі й короткі ноти", "Сьогодні ноти будуть довгі й короткі!", listOf(
            tell("Зафарбована нота з паличкою — чвертка. Вона коротка: та.", "C4 C4 C4 C4", demo = true),
            tell("Порожня нота з паличкою — половинка. Вона вдвічі довша: та-а.", "C4:2 C4:2", demo = true),
            ask("Послухай два звуки. Який довший — перший чи другий?", "E4:1 E4:4", listOf("другий", "друга", "друге", "2"), "Довшим був другий."),
            rhythm("Повтори ритм на будь-якій клавіші: та, та, та-а, та.", "C4 C4 C4:2 C4"),
            rhythm("А тепер: та-а, та, та, та-а.", "C4:2 C4 C4 C4:2"),
            song("Зіграй мелодію: остання нота довга.", "C4 D4 E4 D4 C4:2", guide = true, names = true),
        )),
        MusicPlan("Ноти фа і соль", "Сьогодні п'ять нот — для всіх п'яти пальчиків!", listOf(
            tell("Після мі йдуть фа і соль. Фа — ліворуч від трьох чорних клавіш.", "F4:2 G4:2", demo = true),
            find("Натисни фа, ліворуч від трьох чорних.", "F4", guide = true, names = true),
            find("Натисни соль, праворуч від фа.", "G4", guide = true, names = true),
            tell("На нотному стані соль живе на другій лінійці. Саме там починається завиток скрипкового ключа.", "G4:2"),
            find("Прочитай і натисни.", "G4"),
            find("А це яка?", "F4"),
            song("Усі пальчики по черзі: вгору.", "C4 D4 E4 F4 G4:2", names = true),
            song("І вниз.", "G4 F4 E4 D4 C4:2"),
        )),
        MusicPlan("Пісенька про баранчика", "Сьогодні вивчимо першу справжню пісеньку — про баранчика!", listOf(
            song("Послухай початок і повтори.", LAMB_A, guide = true, names = true),
            song("А тепер продовження.", LAMB_B, guide = true, names = true),
            song("Ще раз початок, тепер читай ноти сам чи сама.", LAMB_A, demo = false),
            song("А тепер усе разом!", "$LAMB_A $LAMB_B", names = true, demo = false),
        )),
        MusicPlan("Дзвіночки", "Сьогодні зіграємо новорічну пісню про дзвіночки!", listOf(
            rhythm("Спершу ритм: та, та, та-а, та, та, та-а.", "E4 E4 E4:2 E4 E4 E4:2"),
            song("Початок — лише нота мі.", JINGLE_A, guide = true, names = true),
            song("А тепер продовження. Порожня нота без палички — ціла, найдовша.", JINGLE_B, guide = true, names = true),
            song("Усе разом!", "$JINGLE_A $JINGLE_B", demo = false),
        )),
        MusicPlan("Ода до радості", "Сьогодні зіграємо мелодію великого композитора Бетховена!", listOf(
            tell("Риски ділять ноти на такти. У кожному такті рахуємо: раз, два, три, чотири.", "E4 E4 F4 G4 G4 F4 E4 D4", names = false, demo = true, bar = 4),
            song("Зіграй перші два такти.", "E4 E4 F4 G4 G4 F4 E4 D4", guide = true, names = true, demo = false, bar = 4),
            song("А тепер далі. Крапка біля ноти робить її трохи довшою.", "C4 C4 D4 E4 E4:1.5 D4:0.5 D4:2", guide = true, names = true, bar = 4),
            song("Увесь перший рядок.", ODE_A, demo = false, bar = 4),
            song("Другий рядок закінчується на до.", ODE_B, bar = 4),
        )),
        MusicPlan("Гама до мажор", "Сьогодні зберемо всі сім нот!", listOf(
            tell("Після соль живуть ля та сі, а далі знову до — вища.", "A4:2 B4:2 C5:2", demo = true),
            find("Натисни ля.", "A4", guide = true, names = true),
            find("Натисни сі, праворуч від трьох чорних.", "B4", guide = true, names = true),
            tell("Усі ноти по порядку — це гама. Після мі підклади великий палець під долоньку й грай далі.", "C4 D4 E4 F4 G4 A4 B4 C5", demo = true),
            song("Зіграй гаму вгору.", "C4 D4 E4 F4 G4 A4 B4 C5", guide = true, names = true, demo = false),
            song("А тепер униз.", "C5 B4 A4 G4 F4 E4 D4 C4", names = true, demo = false),
            find("Прочитай ноту.", "A4"),
            find("І ще одну.", "B4"),
        )),
        MusicPlan("Зірочка", "Сьогодні зіграємо пісеньку про зірочку!", listOf(
            song("Послухай початок і повтори. Від до до соль треба стрибнути.", STAR_A, guide = true, names = true, bar = 4),
            song("Тепер зірочка спускається.", STAR_B, guide = true, names = true, bar = 4),
            song("Середина пісеньки.", "G4 G4 F4 F4 E4 E4 D4:2", names = true, bar = 4),
            song("А тепер початок і спуск разом.", "$STAR_A $STAR_B", demo = false, bar = 4),
        )),
        MusicPlan("Восьмі ноти і Щедрик", "Сьогодні зіграємо Щедрика — українську щедрівку, яку співає весь світ!", listOf(
            tell("Нота з хвостиком — восьма. Вона вдвічі швидша за чвертку: ті-ті.", "B4:0.5 B4:0.5 B4", names = false, demo = true),
            rhythm("Повтори ритм: та, ті-ті, та.", "C5 C5:0.5 C5:0.5 C5"),
            song("А це сам Щедрик: до, сі, до, ля.", SHCHEDRYK, guide = true, names = true, bar = 3),
            song("Щедрик повторюється. Зіграй двічі.", "$SHCHEDRYK $SHCHEDRYK", names = true, bar = 3),
            song("А тепер тричі, і слідкуй за ритмом.", "$SHCHEDRYK $SHCHEDRYK $SHCHEDRYK", demo = false, strict = true, bar = 3),
        )),
        MusicPlan("Братик Яків", "Сьогодні зіграємо французьку пісеньку про братика Якова!", listOf(
            tell("Цифри на початку кажуть, скільки рахувати в такті. Чотири чверті — рахуємо до чотирьох.", JACOB, names = false, demo = true, bar = 4),
            song("Перша частина.", JACOB, names = true, demo = false, strict = true, bar = 4),
            song("Друга частина.", JACOB_B, names = true, strict = true, bar = 4),
            song("Третя — зі швидкими нотами.", "$JACOB_C $JACOB_C", guide = true, names = true, bar = 4),
            song("А тепер разом першу і другу.", "$JACOB $JACOB_B", demo = false, bar = 4),
        )),
        MusicPlan("Дієз і бемоль", "Сьогодні заграють чорні клавіші!", listOf(
            tell("Решіточка перед нотою — дієз. Він веде на чорну клавішу праворуч.", "F4:2 F#4:2", demo = true),
            find("Натисни фа-дієз.", "F#4", guide = true, names = true),
            tell("А схожий на маленьку букву бе знак — бемоль. Він веде на чорну клавішу ліворуч.", "B4:2 Bb4:2", demo = true),
            find("Натисни сі-бемоль.", "Bb4", guide = true, names = true),
            find("Прочитай ноту й натисни.", "F#4"),
            find("А цю?", "Bb4"),
            song("Гама соль мажор — з одним дієзом.", "G4 A4 B4 C5 D5 E5 F#5 G5", guide = true, names = true),
        )),
        MusicPlan("До Елізи", "Сьогодні зіграємо початок знаменитої п'єси Бетховена «До Елізи»!", listOf(
            song("Спершу мі та ре-дієз по черзі.", "E5:0.5 D#5:0.5 E5:0.5 D#5:0.5 E5:0.5", guide = true, names = true),
            song("Далі сі, ре, до, ля.", "B4:0.5 D5:0.5 C5:0.5 A4:2", guide = true, names = true),
            song("А тепер усе разом.", ELISE, names = true),
            song("І ще раз, читаючи ноти.", ELISE, demo = false),
        ), beatMs = 800),
        MusicPlan("З днем народження", "Сьогодні вивчимо пісню-подарунок — «З днем народження»!", listOf(
            song("Перший рядок.", "G4:0.5 G4:0.5 A4 G4 C5 B4:2", guide = true, names = true),
            song("Другий рядок.", "G4:0.5 G4:0.5 A4 G4 D5 C5:2", guide = true, names = true),
            song("Третій — з великим стрибком угору.", "G4:0.5 G4:0.5 G5 E5 C5 B4 A4:2", guide = true, names = true),
            song("І останній.", "F5:0.5 F5:0.5 E5 C5 D5 C5:2", guide = true, names = true),
            song("Вітаємо! Уся пісня.", "G4:0.5 G4:0.5 A4 G4 C5 B4:2 G4:0.5 G4:0.5 A4 G4 D5 C5:2 " +
                "G4:0.5 G4:0.5 G5 E5 C5 B4 A4:2 F5:0.5 F5:0.5 E5 C5 D5 C5:2", names = true, demo = false),
        )),
        MusicPlan("Ліва рука і басовий ключ", "Сьогодні грає ліва рука!", listOf(
            tell("Низькі ноти записують із басовим ключем — він схожий на вухо з двома крапками.", "C4:2 B3:2 A3:2 G3:2 F3:2", demo = true),
            find("Постав великий палець лівої руки на до. Натисни до.", "C4", guide = true, names = true),
            song("Крокуємо вниз лівою рукою: до, сі, ля, соль, фа.", "C4 B3 A3 G3 F3:2", guide = true, names = true, bar = 4),
            find("Дві крапки ключа показують, де живе фа. Натисни її.", "F3"),
            find("А це яка нота?", "A3"),
            song("Мелодія для лівої руки.", "F3 G3 A3 F3 A3 B3 C4:2", names = true, bar = 4),
        )),
        MusicPlan("Дві ноти разом", "Сьогодні ноти дружитимуть — заграють по дві!", listOf(
            tell("Коли ноти стоять одна над одною, їх натискають разом. Послухай до і мі.", "C4+E4:2", demo = true),
            song("Натисни до і мі разом, двома пальчиками.", "C4+E4:2", guide = true, names = true, demo = false),
            song("А тепер мі і соль разом.", "E4+G4:2", guide = true, names = true),
            song("Прочитай і натисни разом.", "D4+F4:2", names = true, demo = false),
            song("Пари крокують угору.", "C4+E4 D4+F4 E4+G4:2", guide = true, names = true),
            song("Угору і вниз.", "C4+E4 D4+F4 E4+G4 D4+F4 C4+E4:2", names = true),
        )),
        MusicPlan("Акорди", "Сьогодні заграють одразу три ноти — це акорд!", listOf(
            tell("Три ноти разом — це акорд, наче маленький оркестр. Послухай: до, мі, соль.", "C4+E4+G4:4", demo = true),
            song("Натисни до, мі і соль разом: великим, середнім пальцем і мізинцем.", "C4+E4+G4:2", guide = true, names = true, demo = false),
            song("Акорд від фа.", "F4+A4+C5:2", guide = true, names = true),
            song("Акорд від соль.", "G4+B4+D5:2", guide = true, names = true),
            ask("Послухай акорд. Він веселий чи сумний?", "A4+C5+E5:3", SAD, "Цей акорд сумний, його називають мінорним."),
            ask("А цей — веселий чи сумний?", "C4+E4+G4:3", HAPPY, "Цей акорд веселий, його називають мажорним."),
            song("Чотири акорди поспіль. Не поспішай.", CHORDS, guide = true, names = true, bar = 4),
        )),
        MusicPlan("Дві руки разом", "Сьогодні обидві руки гратимуть разом!", listOf(
            tell("Тепер нотних станів два: верхній — для правої руки, нижній — для лівої.", "G3+E4:2", demo = true),
            find("Ліва рука: натисни соль.", "G3", guide = true, names = true),
            song("А тепер разом: ліва — соль, права — мі.", "G3+E4:2", guide = true, names = true),
            song("Ліва крокує вниз і повертається.", "G3+E4:2 F3+D4:2 G3+E4:2", guide = true, names = true),
            song("Ліва допомагає правій лише на початку такту.", "G3+E4 E4 D4 C4 G3+D4:2 G3+E4:2", guide = true, names = true, bar = 4),
        )),
        MusicPlan("Дзвіночки й Ода двома руками", "Сьогодні зіграємо знайомі мелодії двома руками, як справжні піаністи!", listOf(
            song("Дзвіночки двома руками. Спершу початок.", "G3+E4 E4 E4:2 G3+E4 E4 E4:2", guide = true, names = true, bar = 4),
            song("Уся мелодія дзвіночків.", JINGLE_TWO, names = true, bar = 4),
            song("Ода до радості, перший рядок.", ODE_TWO_A, guide = true, names = true, bar = 4),
            song("І закінчення.", ODE_TWO_B, guide = true, names = true, bar = 4),
            song("А тепер уся Ода!", "$ODE_TWO_A $ODE_TWO_B", names = true, demo = false, bar = 4),
        ), beatMs = 800),
    )
}

/** Наскільки складні вправи після вбудованого курсу: [k] — котрий урок понад нього (з 1), меж немає. */
data class MusicSpec(val k: Int) {
    val bass = k % 4 == 3
    val count = (6 + k).coerceAtMost(48)
    val low = if (bass) MusicNote.LOWEST else MusicNote.MIDDLE_C
    val high = if (bass) MusicNote.MIDDLE_C else (32 + k / 2).coerceAtMost(42)
    /** Найбільший стрибок, у сходинках. */
    val leap = (1 + k / 3).coerceAtMost(7)
    val beats: Set<Float> = when { k < 3 -> setOf(1f, 2f); k < 6 -> setOf(0.5f, 1f, 2f); else -> setOf(0.5f, 1f, 1.5f, 2f) }
    /** Дозволені знаки: буква (0..6) → дієз чи бемоль. */
    val accidentals: Map<Int, Int> = when {
        k < 5 -> emptyMap()
        k < 9 -> mapOf(3 to 1, 6 to -1)
        k < 13 -> mapOf(3 to 1, 0 to 1, 6 to -1)
        else -> mapOf(3 to 1, 0 to 1, 4 to 1, 6 to -1, 2 to -1)
    }
    val strict = k >= 2
    val names = k < 2
    val guide = k < 3
    val beatMs = (720 - 15 * k).coerceAtLeast(380)

    /** Скільки нот разом (спершу по одній — нове щойно вивчене закріплюється поступово). */
    val together = when { k < 4 -> 1; k < 8 -> 2; else -> 3 }
    /** Права рука веде мелодію, ліва підтримує. */
    val twoHands = k >= 6 && !bass

    fun allows(n: MusicNote): Boolean = n.all.size <= together && MusicNote.separable(n.all) && n.all.all {
        (it.step in low..high || twoHands && it.step in MusicNote.LOWEST until MusicNote.MIDDLE_C) &&
            (it.alter == 0 || accidentals[it.letter] == it.alter)
    }
}

/** Уроки понад курс: складає модель (з перевіркою), а без інтернету чи якщо не вдалося — сама Спіді. */
object MusicGenerator {
    const val SYSTEM = "Ти добрий вчитель музики для дитини 5–7 років, яка вчиться грати на синтезаторі. " +
        "Відповідай ЛИШЕ одним JSON-об'єктом без markdown."

    fun prompt(spec: MusicSpec, learner: String, history: List<String>, weak: List<String>): String = """
        Склади новий урок гри на клавішах. Учень: $learner. Урок ${spec.k}-й після початкового курсу — складніший за попередні.
        Попередні уроки (теми не повторюй): ${history.joinToString(" | ").ifEmpty { "лише початковий курс" }}.
        Ноти, де учень помилявся (відпрацюй їх): ${weak.joinToString(", ").ifEmpty { "немає" }}.
        Ноти записуй "буква[#|b]октава:тривалість", через пробіл, напр. "C4:1 D4:0.5 E4:2" (1 — чверть, C4 — до першої октави).
        Лише ноти від ${MusicNote(if (spec.twoHands) MusicNote.LOWEST else spec.low).code} до ${MusicNote(spec.high).code}${if (spec.bass) ", це ліва рука, басовий ключ" else ""}${if (spec.twoHands) "; мелодія правою рукою від C4, нижче — підтримка лівою" else ""}.
        ${if (spec.together == 1) "По одній ноті, без акордів." else "Подекуди (на початку такту) — до ${spec.together} нот разом через плюс, напр. \"C4+E4:1\"; між ними щонайменше 3 півтони, не октава й не октава з квінтою чи терцією."}
        Знаки: ${spec.accidentals.entries.joinToString(", ") { MusicNote(28 + it.key, it.value).code.dropLast(1) }.ifEmpty { "лише білі клавіші" }}.
        Тривалості: ${spec.beats.joinToString(", ")}; такт — 4 чверті. Стрибки — до ${spec.leap} сходинок.
        Мелодія своя, наспівна, з повторами; закінчується довгою нотою. Не видавай її за відому пісню.
        Формат:
        {"topic":"коротка назва українською","intro":"1 речення, весело",
         "tasks":[{"kind":"tell","say":"1–2 речення: одне нове поняття простими словами","notes":"приклад"},
                  {"kind":"play","say":"що зробити","notes":"одна нота для читання з аркуша"},
                  {"kind":"rhythm","say":"повтори ритм","notes":"4–8 нот C4 різної тривалості"},
                  {"kind":"play","say":"…","notes":"перша фраза мелодії"},
                  {"kind":"play","say":"…","notes":"друга фраза"},
                  {"kind":"play","say":"…","notes":"уся мелодія, близько ${spec.count} нот"}]}
        Завдань 5–8. Текст "say" — на слух, без англійських позначень нот (до, ре, мі…), без звертань за статтю.
    """.trimIndent()

    /** Урок від моделі: лише коли всі ноти дозволені рівнем; null — не годиться. */
    fun parse(text: String, spec: MusicSpec): MusicPlan? = try {
        val o = JSONObject(text.substring(text.indexOf('{'), text.lastIndexOf('}') + 1))
        val arr = o.getJSONArray("tasks")
        var plays = 0
        val tasks = (0 until arr.length()).map { i ->
            val t = arr.getJSONObject(i)
            val kind = Kind.valueOf(t.getString("kind").uppercase())
            val notes = requireNotNull(MusicNote.parse(t.optString("notes")))
            require(kind != Kind.ASK && t.getString("say").isNotBlank())
            require(notes.all(spec::allows) && notes.size <= spec.count + 8)
            require(kind == Kind.TELL || notes.isNotEmpty())
            require(kind != Kind.RHYTHM || notes.size >= 3)
            val melody = kind == Kind.PLAY && notes.size > 1
            // Перші фрази — з прикладом, найдовша (вся мелодія) — самостійно.
            val first = melody && plays++ < 2
            MusicTask(kind, t.getString("say"), notes, guide = kind == Kind.TELL || first && spec.guide,
                names = kind == Kind.TELL || melody && spec.names, demo = kind != Kind.PLAY || first,
                strict = kind == Kind.RHYTHM || melody && spec.strict, bar = if (notes.size > 1 && kind != Kind.RHYTHM) 4 else 0)
        }
        require(tasks.size in 4..10 && tasks.count { it.kind == Kind.PLAY && it.notes.size > 1 } >= 2)
        MusicPlan(o.getString("topic").also { require(it.isNotBlank()) }, o.optString("intro"), tasks, spec.beatMs)
    } catch (e: Exception) {
        null
    }

    /** Без моделі: читання слабких нот, ритм і нова мелодія частинами й цілком. */
    fun local(spec: MusicSpec, weak: List<String>, random: Random = Random): MusicPlan {
        val pool = (spec.low..spec.high).flatMap { s ->
            listOfNotNull(MusicNote(s), spec.accidentals[Math.floorMod(s, 7)]?.let { MusicNote(s, it) })
        }
        val reading = (pool.filter { it.ua in weak }.shuffled(random) + pool.shuffled(random)).distinct().take(3)
        val a = accompany(spec, phrase(spec, (spec.count + 1) / 2, random, final = false), random)
        val b = accompany(spec, phrase(spec, spec.count / 2, random, final = true), random)
        val beat = phrase(spec, (4 + spec.k / 3).coerceAtMost(10), random, final = true).map { it.copy(step = MusicNote.MIDDLE_C, alter = 0) }
        fun melody(say: String, notes: List<MusicNote>, demo: Boolean, guide: Boolean) = MusicTask(Kind.PLAY, say, notes,
            guide = guide, names = spec.names, demo = demo, strict = spec.strict, bar = 4)
        return MusicPlan(
            if (spec.bass) "Нова мелодія для лівої руки, номер ${spec.k}" else "Нова мелодія номер ${spec.k}",
            "Я вигадала для тебе нову мелодію!",
            reading.mapIndexed { i, n -> MusicTask(Kind.PLAY, listOf("Прочитай ноту й натисни її.", "А це яка нота?", "І ще одна.")[i], listOf(n)) } +
                listOfNotNull((a + b).filter { it.with.isNotEmpty() }.maxByOrNull { it.with.size }?.let {
                    MusicTask(Kind.PLAY, "Ці ноти натисни разом.", listOf(it.copy(beats = 2f, with = it.with.map { w -> w.copy(beats = 2f) })), guide = true, names = true, demo = true)
                }) +
                MusicTask(Kind.RHYTHM, "Повтори ритм на будь-якій клавіші.", beat, demo = true, strict = true) +
                melody("Послухай початок мелодії й повтори.", a, demo = true, guide = spec.guide) +
                melody("А тепер продовження.", b, demo = true, guide = spec.guide) +
                melody("Уся мелодія разом!", a + b, demo = false, guide = false),
            spec.beatMs,
        )
    }

    /** На сильну долю такту — ще ноти: ліва рука, терція чи акорд (скільки дозволяє [spec]). */
    internal fun accompany(spec: MusicSpec, melody: List<MusicNote>, random: Random): List<MusicNote> {
        if (spec.together == 1) return melody
        var at = 0f
        return melody.map { n ->
            val strong = at % 4f == 0f
            at += n.beats
            if (!strong || random.nextInt(4) == 0) return@map n
            val hand = if (spec.twoHands) (MusicNote.LOWEST until MusicNote.MIDDLE_C).shuffled(random) else emptyList()
            val near = listOf(n.step + 2, n.step + 4, n.step - 2)
            var best = n
            for (s in hand.take(4) + near) {
                val more = best.copy(with = best.with + MusicNote(s, 0, n.beats))
                if (spec.allows(more) && consonant(more)) best = more
            }
            best
        }
    }

    /** Без різких сполучень: терції, кварти, квінти, сексти. */
    private fun consonant(n: MusicNote): Boolean = n.all.indices.all { i -> (i + 1 until n.all.size).all { j ->
        Math.floorMod(n.all[i].midi - n.all[j].midi, 12) in setOf(3, 4, 5, 7, 8, 9) } }

    /** Фраза ≈[count] нот цілими тактами по 4; [final] — закінчити на до (стійко), інакше — деінде. */
    internal fun phrase(spec: MusicSpec, count: Int, random: Random, final: Boolean): List<MusicNote> {
        val beats = mutableListOf<Float>()
        while (true) {
            var left = 4f
            // Останній такт: наприкінці — довга нота.
            val last = beats.size >= count - 3
            if (last) left = 2f
            while (left > 0f) {
                when (val b = spec.beats.filter { it <= left }.random(random)) {
                    0.5f -> if (left >= 1f) { beats += 0.5f; beats += 0.5f; left -= 1f }
                    1.5f -> if (left >= 2f) { beats += 1.5f; beats += 0.5f; left -= 2f }
                    else -> { beats += b; left -= b }
                }
            }
            if (last) { beats += 2f; break }
        }
        val home = MusicNote.MIDDLE_C
        var step = if (spec.bass) home - random.nextInt(0, 3) else home + random.nextInt(0, 3)
        return beats.mapIndexed { i, b ->
            if (i > 0) {
                val moves = (-spec.leap..spec.leap).filter { step + it in spec.low..spec.high && it != 0 }
                // Частіше сусідні ноти: мелодія, а не випадкові стрибки.
                step += if (random.nextInt(3) > 0) moves.filter { kotlin.math.abs(it) == 1 }.random(random) else moves.random(random)
            }
            val end = i == beats.lastIndex
            if (end && final) step = home
            val alter = spec.accidentals[Math.floorMod(step, 7)]?.takeIf { !end && random.nextInt(4) == 0 } ?: 0
            MusicNote(step, alter, b)
        }
    }
}

/** Урок у JSON — щоб перерваний продовжити з того самого місця (і складений моделлю теж). */
object MusicPlanJson {
    fun write(p: MusicPlan): JSONObject = JSONObject().put("topic", p.topic).put("intro", p.intro).put("beatMs", p.beatMs)
        .put("tasks", JSONArray().apply {
            p.tasks.forEach { t ->
                put(JSONObject().put("kind", t.kind.name).put("say", t.say).put("notes", t.notes.joinToString(" "))
                    .put("guide", t.guide).put("names", t.names).put("demo", t.demo).put("strict", t.strict).put("bar", t.bar)
                    .put("answers", JSONArray(t.answers)).put("explain", t.explain))
            }
        })

    fun read(o: JSONObject): MusicPlan? = try {
        val arr = o.getJSONArray("tasks")
        MusicPlan(o.getString("topic"), o.getString("intro"), (0 until arr.length()).map { i ->
            val t = arr.getJSONObject(i)
            val answers = t.getJSONArray("answers")
            MusicTask(Kind.valueOf(t.getString("kind")), t.getString("say"), requireNotNull(MusicNote.parse(t.getString("notes"))),
                t.getBoolean("guide"), t.getBoolean("names"), t.getBoolean("demo"), t.getBoolean("strict"), t.getInt("bar"),
                (0 until answers.length()).map { answers.getString(it) }, t.getString("explain"))
        }, o.getInt("beatMs"))
    } catch (e: Exception) {
        null
    }
}
