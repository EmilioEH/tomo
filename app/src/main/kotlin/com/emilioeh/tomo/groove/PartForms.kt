package com.emilioeh.tomo.groove

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.tape.TapeUi
import com.emilioeh.tomo.tape.beatsIn
import com.emilioeh.tomo.ui.being.Cluster
import com.emilioeh.tomo.ui.being.Melter
import com.emilioeh.tomo.ui.being.Mood
import com.emilioeh.tomo.ui.being.PathPen
import com.emilioeh.tomo.ui.being.rememberFrames
import com.emilioeh.tomo.ui.parts.SongTime
import com.emilioeh.tomo.ui.theme.Side
import com.emilioeh.tomo.ui.theme.iconOutline
import com.emilioeh.tomo.ui.theme.print
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min

val GroovePart.side: Side get() = if (ordinal % 2 == 0) Side.LEFT else Side.RIGHT

/** Draws one living form into a box. Only Tomo ever has two forms and a lens. */
class FormPicture(fine: Int) {
    private val melter = Melter(fine)
    private val pen = PathPen()

    fun trace(form: Cluster, cx: Float, cy: Float, w: Float, h: Float): Path {
        val home = iconOutline(form.side, Float.NaN)
        val ax = w / home.width
        val ay = h / home.height
        pen.begin(ax, ay, cx - (home.left + home.width / 2) * ax, cy - (home.top + home.height / 2) * ay)
        melter.trace(form.balls, null, pen)
        return pen.path
    }

    fun draw(on: DrawScope, form: Cluster, cx: Float, cy: Float, w: Float, h: Float, color: Color, grain: Brush? = null) = with(on) { print(trace(form, cx, cy, w, h), color, grain) }
}

/** The pebble of one part. It keeps time in its own small way, and the big moves stay Tomo's. */
class LivingPart(val part: GroovePart) {
    val form = Cluster(part.side, part.ordinal * 2.3f)
    var size = 1f
        private set
    var glow = 0f
        private set
    private var growing = 0f
    private var puddle = 0f
    private var tall = 0f
    private var swirl = 0f

    /** One of its notes sounds now. */
    fun sound(note: GrooveNote, beat: Double, kind: GroovePart = part) {
        when (kind) {
            GroovePart.DRUMS -> when (note.drum) {
                DrumVoice.KICK -> form.kick(0f, 150f)
                DrumVoice.SNARE, DrumVoice.CLAP -> form.kick(0f, -150f)
                else -> form.kick(if (beat % 1 > .1) 30f else -30f, 0f)
            }
            GroovePart.BASS -> form.kick(if (beat % 4 < 2) 95f else -95f, 45f)
            GroovePart.RHYTHM -> if (note.chord != null) swell(1.1f) else form.kick(0f, -40f)
            GroovePart.LEAD -> form.kick(0f, -130f)
            else -> form.kick(if ((note.sound ?: 0) % 2 == 0) 70f else -70f, -80f)
        }
        glow = maxOf(glow, .5f)
    }

    fun swell(much: Float) {
        growing += 1.5f * much
        form.swell(much)
    }

    /** A new take opens up. */
    fun bloom() {
        form.bud()
        size = .7f
        growing = 4f
        glow = 1f
    }

    fun shake() { swirl += 6 }

    fun step(dt: Float, t: Float, muted: Boolean, recording: Boolean, sway: Float) {
        puddle += ((if (muted) 1f else 0f) - puddle) * min(1f, dt * 4)
        tall += ((if (recording) .5f else 0f) - tall) * min(1f, dt * 4)
        swirl *= exp(-dt * 2.2f)
        glow *= exp(-dt * 5)
        growing += ((1 - size) * 170 - growing * 13) * dt
        size += growing * dt
        form.step(dt, t, Mood(lively = .8f, stiff = 1.9f, puddle = puddle, tall = tall, swirl = swirl, sway = sway))
    }

    fun rest(muted: Boolean) {
        puddle = if (muted) 1f else 0f
        size = 1f
        growing = 0f
        glow = 0f
        swirl = 0f
        form.rest(puddle)
    }
}

/** The pebbles of all parts, the same ones on the bar and on Arrange. */
class PartForms {
    val all = GroovePart.entries.map(::LivingPart)
    operator fun get(part: GroovePart) = all[part.ordinal]
    private var t = 0f
    private var lastBeat = -1.0
    private var seenLetter = 0
    /** Told of every note that is due, as the pebbles hear it. */
    var onNote: (GroovePart, GrooveNote) -> Unit = { _, _ -> }
    private val seenCounts = IntArray(GroovePart.entries.size) { -1 }

    /** New takes open up, and what was taken out shakes. */
    fun watch(groove: GrooveUi, less: Boolean) = GroovePart.entries.forEach { part ->
        val count = groove.of(part).book.now.takes.size
        val before = seenCounts[part.ordinal]
        seenCounts[part.ordinal] = count
        if (less || before < 0 || seenLetter != groove.letter) return@forEach
        if (count > before) this[part].bloom() else if (count < before) this[part].shake()
    }.also { seenLetter = groove.letter }

    fun follow(seconds: Float, groove: GrooveUi, tape: TapeUi, beats: Double) {
        t += seconds
        val at = tape.now.beatsIn(beats)?.takeIf { it >= 0 }
        for (one in all) {
            val i = one.part.ordinal
            val loop = tape.now.loops[i]
            val quiet = tape.now.isQuiet(i)
            val now = groove.heard(one.part)
            if (at != null && lastBeat >= 0 && at > lastBeat && at - lastBeat < 1 && !quiet && loop.bars == 0 && now.hasNotes) {
                val from = lastBeat.mod(now.beats.toDouble())
                val to = from + at - lastBeat
                for (note in now.timing.notes) if (note.beat > from && note.beat <= to || note.beat + now.beats <= to) {
                    one.sound(note.note, note.beat, groove.kind(one.part))
                    onNote(one.part, note.note)
                }
            }
            val sway = if (groove.kind(one.part) == GroovePart.BASS && at != null && !quiet && now.hasNotes) (at * PI / 2).toFloat() else 0f
            val recording = loop.state == LoopState.RECORDING || groove.recording && tape.chosen == i
            val steps = kotlin.math.ceil(seconds.coerceAtMost(.1f) / .017f).toInt().coerceAtLeast(1)
            repeat(steps) { one.step(seconds.coerceAtMost(.1f) / steps * if (tape.now.braking) .45f else 1f, t + i, quiet, recording, sway) }
        }
        lastBeat = at ?: -1.0
    }

    fun rest(tape: TapeUi) = all.forEach { it.rest(tape.now.isQuiet(it.part.ordinal)) }
}

/** Runs the pebbles while there is something to see. Read the state where they are drawn. */
@Composable
fun rememberPartFrames(forms: PartForms, groove: GrooveUi, tape: TapeUi, time: SongTime, less: Boolean, always: Boolean): State<Long> {
    val nowGroove by rememberUpdatedState(groove)
    val nowTape by rememberUpdatedState(tape)
    LaunchedEffect(groove.parts) { forms.watch(groove, less) }
    if (less) forms.rest(tape)
    val busy = tape.now.playing || groove.recording || always
    return rememberFrames(running = busy, slow = { !nowTape.now.playing }) { forms.follow(it, nowGroove, nowTape, time.tape.doubleValue) }
}
