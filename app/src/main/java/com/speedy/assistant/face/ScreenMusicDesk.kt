package com.speedy.assistant.face

import android.app.Activity
import android.os.SystemClock
import com.speedy.assistant.school.HeardNote
import com.speedy.assistant.school.MusicDesk
import com.speedy.assistant.school.MusicNote
import com.speedy.assistant.school.MusicTask
import com.speedy.assistant.voice.NoteEar
import com.speedy.assistant.voice.NotePlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Урок музики на телефоні: [MusicView], [NotePlayer] і [NoteEar]. */
class ScreenMusicDesk(
    private val activity: Activity,
    private val face: FaceView,
    private val view: MusicView,
    private val scope: CoroutineScope,
) : MusicDesk {
    private val notes = Channel<HeardNote>(Channel.UNLIMITED)
    @Volatile private var listening = false
    /** Натиснули на екрані — динамік звучить, мікрофон цю саму ноту не рахує вдруге. */
    @Volatile private var ownSoundUntil = 0L
    private val ear = NoteEar { n -> if (SystemClock.uptimeMillis() > ownSoundUntil) notes.trySend(n) }

    /** Щойно натиснуті на екрані клавіші й коли (головний потік). */
    private val pressed = mutableListOf<Pair<Int, Long>>()

    init {
        view.onKey = { midi ->
            if (listening) {
                val now = SystemClock.uptimeMillis()
                ownSoundUntil = now + KEY_MS + 500
                // Кілька клавіш разом: кількома пальцями чи одним, але швидко.
                pressed.removeAll { now - it.second > TOGETHER_MS }
                pressed += midi to now
                notes.trySend(HeardNote(midi.toFloat(), now, pressed.map { it.first }.toSet()))
                scope.launch { NotePlayer.play(listOf(listOf(midi) to KEY_MS)) }
            }
        }
    }

    override fun show(task: MusicTask, done: Int, guide: Boolean) = activity.runOnUiThread {
        if (view.visibility != android.view.View.VISIBLE) face.showPicture(listOf(emptyList())) // очі меншають і йдуть угору
        view.show(task, done, guide)
    }

    override fun flash(note: HeardNote, right: Boolean) = activity.runOnUiThread {
        pressed.clear()
        view.flash(if (note.together.isEmpty()) listOf(note.midi) else note.together.map { it.toFloat() }, right)
    }

    override suspend fun play(notes: List<MusicNote>, beatMs: Int, visible: Boolean) {
        try {
            NotePlayer.play(notes.map { it.all.map { n -> n.midi } to (it.beats * beatMs).toInt() }) { i ->
                if (visible) activity.runOnUiThread { view.playing(i) }
            }
        } finally {
            if (visible) activity.runOnUiThread { view.playing(-1) }
        }
    }

    override fun startEar(poly: Boolean): Boolean {
        while (notes.tryReceive().isSuccess) Unit // старе
        listening = true
        return ear.start(poly)
    }

    override fun stopEar() {
        listening = false
        ear.stop()
    }

    override suspend fun next(idleMs: Long): HeardNote? = withTimeoutOrNull(idleMs) { notes.receive() }

    override fun hide() = activity.runOnUiThread { view.clear(); face.showPicture(null) }

    private companion object {
        const val KEY_MS = 450
        const val TOGETHER_MS = 1_500L
    }
}
