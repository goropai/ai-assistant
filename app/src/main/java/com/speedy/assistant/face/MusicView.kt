package com.speedy.assistant.face

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import com.speedy.assistant.school.MusicEar
import com.speedy.assistant.school.MusicNote
import com.speedy.assistant.school.MusicTask
import kotlin.math.min

/**
 * Урок музики: нотний стан (по [PAGE] нот; для двох рук — два стани) і клавіатура під ним, над ними — маленькі очі. Зіграні ноти
 * зелені, поточна — помаранчева. Клавіші на екрані теж грають; дотик поза ними — до обличчя (зупинити).
 */
class MusicView(context: Context) : View(context) {
    private val density = resources.displayMetrics.density
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = LINE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
    private val path = Path()
    private val rect = RectF()

    private var task: MusicTask? = null
    private var done = 0
    private var guide = false
    private var playing = -1
    private var flashed: List<Float> = emptyList()
    private var flashRight = false
    private val endFlash = Runnable { flashed = emptyList(); invalidate() }

    /** Натиснули клавішу на екрані (MIDI). */
    var onKey: (Int) -> Unit = {}

    fun show(task: MusicTask, done: Int, guide: Boolean) {
        this.task = task
        this.done = done
        this.guide = guide
        playing = -1
        visibility = VISIBLE
        invalidate()
    }

    /** Спіді грає приклад: котра нота звучить (−1 — жодна). */
    fun playing(index: Int) { playing = index; invalidate() }

    fun flash(midis: List<Float>, right: Boolean) {
        flashed = midis
        flashRight = right
        removeCallbacks(endFlash)
        postDelayed(endFlash, 450)
        invalidate()
    }

    fun clear() {
        task = null
        flashed = emptyList()
        visibility = GONE
    }

    private val active: Int get() = if (playing >= 0) playing else done

    override fun onDraw(canvas: Canvas) {
        val t = task ?: return
        if (t.notes.isNotEmpty()) drawStaff(canvas, t)
        drawKeys(canvas, t)
    }

    // ---- Нотний стан ----

    private fun drawStaff(c: Canvas, t: MusicTask) {
        val grand = MusicNote.twoHands(t.notes)
        val g = if (grand) min(height * 0.021f, width * 0.032f) else min(height * 0.030f, width * 0.032f)
        // Два стани: верхній (права рука) і нижній (ліва), між ними — місце для до першої октави.
        val upper = if (grand) height * 0.30f else height * 0.47f
        val bottom = if (grand) upper + 9 * g else upper
        val left = width * 0.04f
        val right = width * 0.96f
        val bass = MusicNote.bass(t.notes)
        // Стан: нижня лінійка на екрані й сходинка на ній (соль великої / мі першої октави).
        val staves = if (grand) listOf(upper to 30, bottom to 18) else listOf(bottom to if (bass) 18 else 30)
        line.color = LINE
        line.strokeWidth = maxOf(1.5f * density, g * 0.08f)
        for ((b, _) in staves) for (i in 0..4) c.drawLine(left, b - i * g, right, b - i * g, line)
        if (grand) c.drawLine(left, upper - 4 * g, left, bottom, line)
        for ((b, base) in staves) if (base == 18) bassClef(c, left + g * 1.3f, b - 3 * g, g) else trebleClef(c, left + g * 1.6f, b - g, g)
        var x0 = left + g * if (bass || grand) 4.3f else 3.6f
        if (t.bar > 0) {
            text.color = NOTE; text.textSize = g * 2.4f
            for ((b, _) in staves) {
                c.drawText(t.bar.toString(), x0, b - 2.15f * g, text)
                c.drawText("4", x0, b - 0.15f * g, text)
            }
            x0 += g * 1.4f
        }
        val page = min(active, t.notes.size - 1).coerceAtLeast(0) / PAGE
        val from = page * PAGE
        val shown = t.notes.subList(from, min(from + PAGE, t.notes.size))
        val step = (right - x0) / maxOf(shown.size, 4)
        val names = maxOf(g * 1.25f, 17 * density).coerceAtMost(width * 0.045f)
        var beats = 0f
        for (i in 0 until from) beats += t.notes[i].beats
        shown.forEachIndexed { k, n ->
            val i = from + k
            val x = x0 + step * (k + 0.5f)
            val color = when { playing < 0 && i < done -> GREEN; i == active -> ORANGE; else -> NOTE }
            for ((b, base) in staves) {
                val here = if (!grand) n.all else n.all.filter { (it.step < MusicNote.MIDDLE_C) == (base == 18) }
                if (here.isEmpty()) continue
                fun y(step: Int) = b - (step - base) * g / 2
                drawChord(c, here.map { it to y(it.step) }, x, g, color, up = here.sumOf { it.step } < (base + 4) * here.size)
                line.color = LINE; line.strokeWidth = maxOf(1.5f * density, g * 0.08f)
                // Додаткові лінійки.
                var s = base - 2
                while (s >= here.minOf { it.step }) { c.drawLine(x - g, y(s), x + g, y(s), line); s -= 2 }
                s = base + 10
                while (s <= here.maxOf { it.step }) { c.drawLine(x - g, y(s), x + g, y(s), line); s += 2 }
            }
            if (t.names) {
                text.color = color; text.textSize = min(names, step * 0.42f)
                n.all.sortedByDescending { it.midi }.forEachIndexed { r, one -> c.drawText(short(one), x, bottom + g * 3.6f + r * names * 1.1f, text) }
            }
            beats += n.beats
            if (t.bar > 0 && beats % t.bar == 0f) {
                val bx = x + step / 2
                line.color = LINE; line.strokeWidth = maxOf(1.5f * density, g * 0.08f)
                c.drawLine(bx, bottom, bx, upper - 4 * g, line)
            }
        }
        if (t.notes.size > PAGE) {
            text.color = LINE; text.textSize = g
            c.drawText("${page + 1} / ${(t.notes.size + PAGE - 1) / PAGE}", width / 2f, height * 0.645f, text)
        }
    }

    /** Не "♯"/"♭": Android 7 малює їх як емодзі. */
    private fun short(n: MusicNote) = MusicNote.NAMES[n.letter] + when (n.alter) { 1 -> "#"; -1 -> "b"; else -> "" }

    /** Ноти однієї руки разом: голівки (нота й її y) на спільній паличці. */
    private fun drawChord(c: Canvas, notes: List<Pair<MusicNote, Float>>, x: Float, g: Float, color: Int, up: Boolean) {
        for ((n, y) in notes) drawHead(c, n, x, y, g, color)
        val beats = notes[0].first.beats
        if (beats >= 4f) return
        line.color = color
        line.strokeWidth = g * 0.18f
        val top = notes.minOf { it.second }
        val low = notes.maxOf { it.second }
        val sx = if (up) x + g * 0.55f else x - g * 0.55f
        val end = if (up) top - g * 3.2f else low + g * 3.2f
        c.drawLine(sx, if (up) low - g * 0.15f else top + g * 0.15f, sx, end, line)
        if (beats == 0.5f) {
            val d = if (up) 1f else -1f
            path.reset()
            path.moveTo(sx, end)
            path.cubicTo(sx + g * 0.2f, end + d * g * 0.8f, sx + g * 1.1f, end + d * g * 0.9f, sx + g * 0.7f, end + d * g * 2f)
            c.drawPath(path, line)
        }
    }

    private fun drawHead(c: Canvas, n: MusicNote, x: Float, y: Float, g: Float, color: Int) {
        fill.color = color
        line.color = color
        line.strokeWidth = g * 0.18f
        c.save()
        c.rotate(-20f, x, y)
        rect.set(x - g * 0.62f, y - g * 0.43f, x + g * 0.62f, y + g * 0.43f)
        if (n.beats < 2f) c.drawOval(rect, fill) else c.drawOval(rect, line)
        c.restore()
        if (n.beats == 1.5f || n.beats == 3f) c.drawCircle(x + g * 1.05f, y - g * 0.25f, g * 0.16f, fill)
        if (n.alter > 0) {
            val ax = x - g * 1.35f
            line.strokeWidth = g * 0.12f
            c.drawLine(ax - g * 0.18f, y - g * 0.95f, ax - g * 0.18f, y + g * 1.05f, line)
            c.drawLine(ax + g * 0.18f, y - g * 1.05f, ax + g * 0.18f, y + g * 0.95f, line)
            line.strokeWidth = g * 0.22f
            c.drawLine(ax - g * 0.42f, y - g * 0.22f, ax + g * 0.42f, y - g * 0.42f, line)
            c.drawLine(ax - g * 0.42f, y + g * 0.42f, ax + g * 0.42f, y + g * 0.22f, line)
        } else if (n.alter < 0) {
            val ax = x - g * 1.5f
            line.strokeWidth = g * 0.14f
            path.reset()
            path.moveTo(ax, y - g * 1.6f)
            path.lineTo(ax, y + g * 0.5f)
            path.cubicTo(ax + g * 0.9f, y - g * 0.1f, ax + g * 0.6f, y - g * 0.7f, ax, y - g * 0.2f)
            c.drawPath(path, line)
        }
    }

    /** Скрипковий ключ лінією (знака 𝄞 у шрифтах Android 7 може не бути); [y] — лінійка соль. */
    private fun trebleClef(c: Canvas, x: Float, y: Float, g: Float) {
        path.reset()
        path.moveTo(x + 0.15f * g, y + 0.5f * g)
        path.cubicTo(x - 0.55f * g, y + 0.5f * g, x - 0.6f * g, y - 0.55f * g, x + 0.15f * g, y - 0.6f * g)
        path.cubicTo(x + 1.15f * g, y - 0.6f * g, x + 1.2f * g, y + g, x + 0.1f * g, y + g)
        path.cubicTo(x - 1.5f * g, y + g, x - 1.6f * g, y - 0.9f * g, x - 0.5f * g, y - 1.9f * g)
        path.cubicTo(x + 0.5f * g, y - 2.8f * g, x + 0.75f * g, y - 3.4f * g, x + 0.45f * g, y - 4.2f * g)
        path.cubicTo(x + 0.2f * g, y - 4.7f * g, x - 0.3f * g, y - 4f * g, x - 0.2f * g, y - 3.1f * g)
        path.lineTo(x + 0.45f * g, y + 1.9f * g)
        path.cubicTo(x + 0.5f * g, y + 2.7f * g, x - 0.5f * g, y + 2.8f * g, x - 0.55f * g, y + 2.1f * g)
        line.color = NOTE; line.strokeWidth = g * 0.22f
        c.drawPath(path, line)
        fill.color = NOTE
        c.drawCircle(x - 0.4f * g, y + 2.05f * g, g * 0.26f, fill)
    }

    /** Басовий ключ; [y] — лінійка фа. */
    private fun bassClef(c: Canvas, x: Float, y: Float, g: Float) {
        path.reset()
        path.moveTo(x - 0.5f * g, y)
        path.cubicTo(x - 0.6f * g, y - 1.2f * g, x + g, y - 1.4f * g, x + g, y + 0.1f * g)
        path.cubicTo(x + g, y + 1.2f * g, x + 0.2f * g, y + 2f * g, x - 0.8f * g, y + 2.5f * g)
        line.color = NOTE; line.strokeWidth = g * 0.26f
        c.drawPath(path, line)
        fill.color = NOTE
        c.drawCircle(x - 0.35f * g, y, g * 0.3f, fill)
        c.drawCircle(x + 1.5f * g, y - 0.5f * g, g * 0.17f, fill)
        c.drawCircle(x + 1.5f * g, y + 0.5f * g, g * 0.17f, fill)
    }

    // ---- Клавіатура ----

    private class Key(val midi: Int, val note: MusicNote, val black: Boolean, val box: RectF)

    /** Видимі клавіші: щонайменше октава від до; білі — перші в списку, чорні — поверх. */
    private fun keys(t: MusicTask): List<Key> {
        val low = min(MusicNote.MIDDLE_C, t.notes.flatMap { it.all }.minOfOrNull { it.step } ?: MusicNote.MIDDLE_C)
        val high = maxOf(low + 7, t.notes.flatMap { it.all }.maxOfOrNull { it.step } ?: 0)
        val left = width * 0.03f
        val w = width * 0.94f / (high - low + 1)
        val top = height * 0.66f
        val bottom = height * 0.95f
        val whites = (low..high).map { s ->
            val n = MusicNote(s)
            val x = left + (s - low) * w
            Key(n.midi, n, false, RectF(x, top, x + w, bottom))
        }
        val blacks = whites.dropLast(1).filter { it.note.letter != 2 && it.note.letter != 6 }.map { k ->
            Key(k.midi + 1, k.note.copy(alter = 1), true, RectF(k.box.right - w * 0.3f, top, k.box.right + w * 0.3f, top + (bottom - top) * 0.6f))
        }
        return whites + blacks
    }

    private fun drawKeys(c: Canvas, t: MusicTask) {
        val anyKey = t.kind == MusicTask.Kind.RHYTHM
        val target = t.notes.getOrNull(active)?.all?.map { it.midi }?.takeIf { (guide || playing >= 0) && !anyKey }.orEmpty()
        val all = keys(t)
        // Спалах: клавіша тієї самої ноти, найближча октавою.
        val lit = flashed.mapNotNull { f -> all.filter { MusicEar.classDistance(f, it.midi.toFloat()) <= 0.5f }.minByOrNull { kotlin.math.abs(it.midi - f) } }
        for (k in all) {
            fill.color = when {
                k in lit -> if (flashRight) GREEN else RED
                k.midi in target -> ORANGE
                k.black -> 0xFF202020.toInt()
                else -> Color.WHITE
            }
            val r = 4 * density
            rect.set(k.box)
            if (!k.black) rect.inset(density, 0f)
            c.drawRoundRect(rect, r, r, fill)
            if (k.black) { line.color = 0xFF606060.toInt(); line.strokeWidth = density; c.drawRoundRect(rect, r, r, line) }
            else if (t.names) {
                text.color = 0xFF303030.toInt(); text.textSize = min(k.box.width() * 0.42f, 20 * density)
                c.drawText(MusicNote.NAMES[k.note.letter], k.box.centerX(), k.box.bottom - 10 * density, text)
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val t = task ?: return false
        if (e.actionMasked != MotionEvent.ACTION_DOWN && e.actionMasked != MotionEvent.ACTION_POINTER_DOWN) return true
        val i = e.actionIndex
        val key = keys(t).lastOrNull { it.box.contains(e.getX(i), e.getY(i)) }
        if (key != null) onKey(key.midi)
        // Повз клавіші, але поруч — не зупиняти урок; вище — дотик до обличчя.
        return key != null || e.getY(i) > height * 0.6f
    }

    private companion object {
        const val PAGE = 8
        val LINE = 0xFF9E9E9E.toInt()
        const val NOTE = Color.WHITE
        val GREEN = 0xFF43A047.toInt()
        val ORANGE = 0xFFFF9800.toInt()
        val RED = 0xFFE53935.toInt()
    }
}
