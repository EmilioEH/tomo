package com.emilioeh.tomo.audio.fx

import com.emilioeh.tomo.audio.EngineCommand
import com.emilioeh.tomo.audio.tape.Looper
import com.emilioeh.tomo.audio.tape.TRACKS

/** The name of a part's loudness among the moves. [track] is its number from 0 on. */
fun levelOf(track: Int) = "level.$track"

/** Everything that can move by itself while the jam goes round: the effects on all of it, each part's own, where it stands, and its loudness. */
val MOVABLE: List<String> = (WHOLE_KNOBS - CHOSEN).map { it.id } + (0 until TRACKS).flatMap { track -> TRACK_MOVES.map { it.idOn(track) } + levelOf(track) }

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
        for (slot in KNOBS.indices) still[slot] = KNOBS[slot].start
        for (track in 0 until TRACKS) for (knob in OWN) still[slotOf(track, knob)] = knob.atRest
    }

    private fun slotOf(track: Int, knob: FxKnob) = WHOLE + track * EACH + OWN.indexOf(knob)

    /** Where he puts a knob himself. */
    fun set(knob: FxKnob, value: Float) {
        rack.set(knob, value)
        if (knob in KNOBS && !value.isNaN()) still[KNOBS.indexOf(knob)] = value
    }

    fun set(track: Int, knob: FxKnob, value: Float) {
        trackFx.set(track, knob, value)
        if (track in 0 until TRACKS && knob !in CHOSEN && !value.isNaN()) still[slotOf(track, knob)] = value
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
            rack.set(KNOBS[slot], to)
            return
        }
        val track = (slot - WHOLE) / EACH
        val which = (slot - WHOLE) % EACH
        if (which < OWN.size) trackFx.set(track, OWN[which], to) else looper.move(track, value)
    }

    private companion object {
        /** In the order of [MOVABLE]. */
        val KNOBS = (WHOLE_KNOBS - CHOSEN).toTypedArray()
        val OWN = TRACK_MOVES.toTypedArray()
        val WHOLE = KNOBS.size
        val EACH = OWN.size + 1
    }
}
