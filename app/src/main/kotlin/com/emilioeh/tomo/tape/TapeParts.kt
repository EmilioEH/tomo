package com.emilioeh.tomo.tape

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import com.emilioeh.tomo.TomoModel
import com.emilioeh.tomo.TomoUi
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.fxsample.SoundUi
import com.emilioeh.tomo.groove.GrooveUi
import com.emilioeh.tomo.groove.shown
import com.emilioeh.tomo.ui.parts.SongTime
import com.emilioeh.tomo.ui.parts.fingers

/** Everything the Groove page shows. */
class TapePage(val model: TomoModel, val ui: TomoUi, val tape: TapeUi, val groove: GrooveUi, val sound: SoundUi, val time: SongTime) {
    val loops get() = model.tape
    val parts get() = model.groove
    val part get() = GroovePart.entries[tape.chosen]
    /** Which of the first five the chosen one is like, and what it is called and drawn with. */
    val kind get() = groove.kind(part)
    val color get() = groove.color(part)
    val name get() = groove.name(part)
    private val loop get() = tape.loop

    /** What he plays is being kept right now. */
    val recording get() = groove.recording || tape.now.loops.any { it.state == LoopState.RECORDING || it.state == LoopState.WAITING }

    /** The chosen part holds a recording, which has no notes to change. */
    val holdsSound get() = loop.bars > 0

    /** A part has notes or a recording. */
    fun has(part: GroovePart) = tape.now.loops[part.ordinal].bars > 0 || groove.shown(part).hasNotes

    val canUndo get() = if (holdsSound || !groove.of(part).book.canUndo) loop.canUndo else true
    fun undo() = if (holdsSound || (!groove.of(part).book.canUndo && loop.canUndo)) loops.undo() else parts.undo()
    fun erase() = if (holdsSound) loops.erase() else parts.erase()

    /** There is something to play right now. */
    val canPlay get() = GroovePart.entries.any(::has) || groove.songOn && groove.song.isNotEmpty() && groove.hasAnyNotes

    /** There is something to hear, save or share. */
    val hasMusic get() = tape.now.hasLoops || groove.hasAnyNotes
}

/** There is something going round that he can drag. */
val TapePage.canPull get() = tape.now.playing && canPlay && !recording

/**
 * Drags the music like tape: his finger moves it on, slows it down, stops it or runs it backwards. Letting go jumps back
 * in on the beat. [beats] is how much of the music lies across the whole width.
 */
fun Modifier.dragsTape(page: TapePage, beats: Int): Modifier = composed {
    // Which finger has it, where that came down, and whether it holds the tape.
    val finger = remember { longArrayOf(NOBODY) }
    val from = remember { floatArrayOf(0f) }
    fingers(
        onTouch = { one, at, size ->
            if (finger[0] == NOBODY && page.canPull) {
                finger[0] = one
                from[0] = at.x
                page.loops.pull(0.0)
            } else if (finger[0] == one) {
                page.loops.pull((at.x - from[0]) / size.width.coerceAtLeast(1) * beats.toDouble())
            }
        },
        onUp = { one ->
            if (finger[0] == one) {
                finger[0] = NOBODY
                page.loops.letGoOfTape()
            }
        },
    )
}

private const val NOBODY = Long.MIN_VALUE
