package com.emilioeh.tomo.fxsample

import com.emilioeh.tomo.PhoneSound
import com.emilioeh.tomo.audio.fx.MOVABLE
import com.emilioeh.tomo.audio.fx.Move
import com.emilioeh.tomo.audio.fx.SetMove
import com.emilioeh.tomo.contracts.MoveDoc
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

data class MovesUi(
    /** Every slider he moves now is kept, where in the loop he moves it. */
    val recording: Boolean = false,
    /** Which knob, by its name in a saved jam. */
    val moves: Map<String, Move> = emptyMap(),
) {
    fun hasAny(of: Collection<String>) = of.any { it in moves }
}

/**
 * Knobs that go along with the jam. While he records, a slider keeps what his finger does, exactly where in the loop he does
 * it, and leaves alone what he does not touch. A finger on a slider always wins: its move waits until he lets go. Main thread only.
 */
class MovesModel(
    private val phone: PhoneSound,
    /** Where he is in the jam, in beats since it began. Null while nothing plays. */
    private val heardBeat: () -> Double?,
    /** The jam starts, so that there is something to go along with. */
    private val start: () -> Unit,
    private val onKeep: () -> Unit,
) {
    private val _state = MutableStateFlow(MovesUi())
    val state: StateFlow<MovesUi> = _state

    /** A finger on a slider. */
    private class Hand(val before: Float, val back: (Float) -> Unit, val values: FloatArray?, val bars: Int) {
        var last = 0L // the last point it filled, counted from the start of the jam
        var value = 0f
        var began = false
    }

    private val hands = HashMap<String, Hand>()
    private var seenPlaying = false

    fun record(on: Boolean) {
        if (on == _state.value.recording) return
        if (!on) hands.keys.toList().forEach(::letGo)
        seenPlaying = phone.now.tape.playing
        _state.update { it.copy(recording = on) }
        if (on && !phone.now.tape.playing) start()
    }

    /** The slider [what] is at [value] now, and was at [before] when he took it. [back] puts it there again: only the moved bit moves. */
    fun touch(what: String, value: Float, before: Float, back: (Float) -> Unit) {
        if (what !in MOVABLE) return
        val hand = hands.getOrPut(what) {
            val old = _state.value.moves[what]
            if (old != null) phone.post(SetMove(what, null))
            val bars = old?.bars ?: phone.now.tape.loopBars
            val kept = _state.value.recording
            Hand(before, back, if (kept) old?.values?.copyOf() ?: FloatArray(bars * 4 * Move.PER_BEAT) { Move.STILL } else null, bars)
        }
        fill(hand, value.coerceIn(0f, 1f))
    }

    /** From where the finger was to where it is. A finger that rests fills too. */
    private fun fill(hand: Hand, value: Float) {
        val values = hand.values ?: return
        val beat = heardBeat()
        if (beat == null || beat < -.5) {
            hand.value = value
            return
        }
        val here = floor(beat.coerceAtLeast(0.0) * Move.PER_BEAT).toLong()
        if (!hand.began) {
            hand.began = true
            hand.last = here - 1
            hand.value = value
        }
        val steps = here - hand.last
        for (i in maxOf(1L, steps - values.size + 1)..steps) values[(hand.last + i).mod(values.size)] = hand.value + (value - hand.value) * i / steps
        if (steps <= 0) values[here.mod(values.size)] = value
        hand.last = maxOf(hand.last, here)
        hand.value = value
    }

    fun letGo(what: String) {
        val hand = hands.remove(what) ?: return
        val values = hand.values
        if (values == null || !hand.began) {
            _state.value.moves[what]?.let { phone.post(SetMove(what, it)) }
            return
        }
        fill(hand, hand.value)
        hand.back(hand.before)
        put(what, Move(hand.bars, values))
        onKeep()
    }

    private fun put(what: String, move: Move?) {
        _state.update { it.copy(moves = if (move == null) it.moves - what else it.moves + (what to move)) }
        phone.post(SetMove(what, move))
    }

    /** These stand still again, where their sliders are. */
    fun forget(which: Collection<String>) {
        val gone = which.filter { it in _state.value.moves }
        gone.forEach { put(it, null) }
        if (gone.isNotEmpty()) onKeep()
    }

    /** Where the knob is now by itself, or null when it stands still or a finger has it. */
    fun now(what: String): Float? {
        val move = _state.value.moves[what] ?: return null
        if (what in hands) return null
        return heardBeat()?.takeIf { it >= 0 }?.let(move::at)?.takeIf { it >= 0 }
    }

    /** Called a few times a second. */
    fun look() {
        for (hand in hands.values) if (hand.began) fill(hand, hand.value)
        val playing = phone.now.tape.playing
        if (_state.value.recording && seenPlaying && !playing) record(false)
        if (playing) seenPlaying = true
    }

    // ---- saved jams

    fun describe(): List<MoveDoc> = _state.value.moves.map { (what, move) -> MoveDoc(what, move.bars, move.values.map { (it * 1000).roundToInt() / 1000f }) }

    fun load(saved: List<MoveDoc>) {
        hands.clear()
        val moves = saved.filter { it.what in MOVABLE && it.bars in 1..64 && it.values.isNotEmpty() && it.values.size <= it.bars * 4 * 32 }
            .associate { doc -> doc.what to Move(doc.bars, FloatArray(doc.values.size) { doc.values[it].takeIf { v -> v in 0f..1f } ?: Move.STILL }) }
        for (what in _state.value.moves.keys - moves.keys) phone.post(SetMove(what, null))
        for ((what, move) in moves) phone.post(SetMove(what, move))
        _state.value = MovesUi(moves = moves)
    }
}
