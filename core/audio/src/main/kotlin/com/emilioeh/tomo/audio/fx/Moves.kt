package com.emilioeh.tomo.audio.fx

import com.emilioeh.tomo.audio.EngineCommand
import com.emilioeh.tomo.audio.tape.Looper
import com.emilioeh.tomo.audio.tape.TRACKS

/** The name of a part's loudness among the moves. [track] is its number from 0 on. */
fun levelOf(track: Int) = "level.$track"

/** Everything that can move by itself while the jam goes round: the effects on all of it, each part's own, and its loudness. */
val MOVABLE: List<String> = (FxKnob.entries - FxKnob.ECHO_TIME).map { it.id } + (0 until TRACKS).flatMap { track -> TRACK_KNOBS.map { it.idOn(track) } + levelOf(track) }

/** How a knob goes along with the jam: [values] go evenly around [bars] bars, from 0 to 1. Below 0 it stands where he left it. */
class Move(val bars: Int, val values: FloatArray) {
    /** [beat] counts from the start of the jam. */
    fun at(beat: Double): Float {
        val around = bars * 4.0
        if (values.isEmpty() || around <= 0) return STILL
        val inside = beat.mod(around) / around * values.size
        val index = inside.toInt().coerceIn(0, values.size - 1)
        val here = values[index]
        val next = values[(index + 1) % values.size]
        return if (here < 0 || next < 0) here else here + (next - here) * (inside - index).toFloat()
    }

    companion object {
        const val STILL = -1f

        /** How finely a move is kept. */
        const val PER_BEAT = 8
    }
}

/** [what] is one of [MOVABLE]. Null: it stands still again. */
class SetMove(what: String, val move: Move?) : EngineCommand {
    internal val slot = MOVABLE.indexOf(what)
}

/** Turns the knobs that move by themselves, once for each piece of sound. Audio thread only. */
internal class Moves(private val rack: Rack, private val trackFx: TrackFx, private val looper: Looper) {
    private val still = FloatArray(MOVABLE.size)
    private val moves = arrayOfNulls<Move>(MOVABLE.size)
    private var any = false
    private var moving = false

    init {
        for (knob in FxKnob.entries) if (knob != FxKnob.ECHO_TIME) still[slotOf(knob)] = knob.start
    }

    private fun slotOf(knob: FxKnob) = if (knob > FxKnob.ECHO_TIME) knob.ordinal - 1 else knob.ordinal
    private fun slotOf(track: Int, knob: FxKnob) = WHOLE + track * EACH + when (knob) { FxKnob.WARMTH -> 0; FxKnob.ECHO -> 1; else -> 2 }

    /** Where he puts a knob himself. */
    fun set(knob: FxKnob, value: Float) {
        rack.set(knob, value)
        if (knob != FxKnob.ECHO_TIME && !value.isNaN()) still[slotOf(knob)] = value
    }

    fun set(track: Int, knob: FxKnob, value: Float) {
        trackFx.set(track, knob, value)
        if (track in 0 until TRACKS && !value.isNaN()) still[slotOf(track, knob)] = value
    }

    fun use(slot: Int, move: Move?) {
        if (slot !in moves.indices) return
        moves[slot] = move
        if (move == null) turn(slot, Move.STILL)
        any = false
        for (one in moves) if (one != null) any = true
    }

    /** [beat] counts from the start of the jam. While nothing plays, every knob stands where he left it. */
    fun play(beat: Double, playing: Boolean) {
        if (!any || !playing && !moving) return
        moving = playing
        for (slot in moves.indices) {
            val move = moves[slot] ?: continue
            turn(slot, if (playing) move.at(beat) else Move.STILL)
        }
    }

    private fun turn(slot: Int, value: Float) {
        val to = if (value < 0) still[slot] else value
        if (slot < WHOLE) {
            rack.set(KNOBS[if (slot >= FxKnob.ECHO_TIME.ordinal) slot + 1 else slot], to)
            return
        }
        val track = (slot - WHOLE) / EACH
        when ((slot - WHOLE) % EACH) {
            0 -> trackFx.set(track, FxKnob.WARMTH, to)
            1 -> trackFx.set(track, FxKnob.ECHO, to)
            2 -> trackFx.set(track, FxKnob.SPACE, to)
            else -> looper.move(track, value)
        }
    }

    private companion object {
        val KNOBS = FxKnob.entries.toTypedArray()
        val WHOLE = KNOBS.size - 1
        const val EACH = 4
    }
}
