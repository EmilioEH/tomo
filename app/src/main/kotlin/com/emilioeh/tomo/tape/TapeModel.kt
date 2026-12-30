package com.emilioeh.tomo.tape

import com.emilioeh.tomo.PhoneSound
import com.emilioeh.tomo.audio.tape.ClearTrack
import com.emilioeh.tomo.audio.tape.LetGoOfTape
import com.emilioeh.tomo.audio.tape.LoopSnapshot
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.audio.tape.RecordSource
import com.emilioeh.tomo.audio.tape.PullTape
import com.emilioeh.tomo.audio.tape.SetLoopBars
import com.emilioeh.tomo.audio.tape.SetOverdub
import com.emilioeh.tomo.audio.tape.SetRecordSource
import com.emilioeh.tomo.audio.tape.SetTapePlaying
import com.emilioeh.tomo.audio.tape.SetTapeStop
import com.emilioeh.tomo.audio.tape.SetTrack
import com.emilioeh.tomo.audio.tape.SetTrackLength
import com.emilioeh.tomo.audio.tape.TRACKS
import com.emilioeh.tomo.audio.tape.TapTrack
import com.emilioeh.tomo.audio.tape.TapeSnapshot
import com.emilioeh.tomo.audio.tape.Undo
import com.emilioeh.tomo.contracts.PlayGesture
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** What can be heard on a loop, so that it gets a name by itself. [bit] is how a saved jam keeps it. */
enum class Heard(val word: String) {
    CHORDS("Chords"), HARP("Harp"), NOTES("Notes"), DRUMS("Drums"), SOUNDS("Sounds");

    val bit = 1 shl ordinal
}

data class TapeUi(
    val now: TapeSnapshot,
    /** Whose settings are open. */
    val chosen: Int = 0,
    /** For each loop, the [Heard.bit]s of what was played while it recorded. */
    val heard: List<Int> = List(TRACKS) { 0 },
) {
    val loop: LoopSnapshot get() = now.loops[chosen]

    /** A name for what is on a loop: "Chords", "Drums and harp", or whoever made it. */
    fun nameOf(track: Int): String {
        val names = Heard.entries.filter { heard[track] and it.bit != 0 }.map { it.word }
        val loop = now.loops[track]
        return when {
            names.size == 1 -> names[0]
            names.size == 2 -> "${names[0]} and ${names[1].lowercase()}"
            names.size > 2 -> "A bit of everything"
            loop.hasFm1 && loop.hasPhone -> "You and the FM-1"
            loop.hasFm1 -> "FM-1"
            loop.hasPhone -> "Phone"
            else -> ""
        }
    }
}

/** The four loops. Main thread only. */
class TapeModel(private val phone: PhoneSound) {
    private val _state = MutableStateFlow(TapeUi(phone.now.tape))
    val state: StateFlow<TapeUi> = _state

    /** Takes over how the loops are now. The model asks for it many times a second. */
    fun look(now: TapeSnapshot) = _state.update { before ->
        before.copy(now = now, heard = before.heard.mapIndexed { i, bits -> if (now.loops[i].state == LoopState.EMPTY) 0 else bits })
    }

    /** He played this, so it is on every loop that records now. */
    fun played(gesture: PlayGesture) = when (gesture) {
        is PlayGesture.PlayChord -> if (gesture.chord != null) mark(Heard.CHORDS) else Unit
        is PlayGesture.Strum -> mark(Heard.HARP)
        is PlayGesture.Pad -> if (gesture.velocity > 0) mark(Heard.NOTES) else Unit
        is PlayGesture.Drum -> mark(Heard.DRUMS)
        is PlayGesture.Rhythm -> if (gesture.playing) mark(Heard.DRUMS) else Unit
        else -> Unit
    }

    fun mark(what: Heard) {
        val now = phone.now.tape
        if (now.loops.none { it.state == LoopState.RECORDING }) return
        _state.update { ui -> ui.copy(heard = ui.heard.mapIndexed { i, bits -> if (now.loops[i].state == LoopState.RECORDING) bits or what.bit else bits }) }
    }

    fun setHeard(heard: List<Int>) = _state.update { it.copy(heard = heard) }

    // ---- the big buttons

    /** Record, stop recording, mute or unmute, whatever comes next for this loop. */
    fun tap(track: Int) {
        choose(track)
        phone.post(TapTrack(track))
    }

    fun choose(track: Int) = _state.update { it.copy(chosen = track.coerceIn(0, TRACKS - 1)) }

    fun pause() { phone.post(SetTapePlaying(false)) }
    fun tapeStop(held: Boolean) { phone.post(SetTapeStop(held)) }
    fun pull(beats: Double) { phone.post(PullTape(beats)) }
    fun letGoOfTape() { phone.post(LetGoOfTape) }
    fun setBars(bars: Int) { phone.post(SetLoopBars(bars)) }

    // ---- the chosen loop

    fun setLayer(on: Boolean) { phone.post(SetOverdub(_state.value.chosen, on)) }
    fun undo() { phone.post(Undo(_state.value.chosen)) }
    fun erase() { phone.post(ClearTrack(_state.value.chosen)) }

    fun setVolume(volume: Float) {
        val ui = _state.value
        phone.post(SetTrack(ui.chosen, volume, ui.loop.muted))
    }

    fun setLength(times: Float) { phone.post(SetTrackLength(_state.value.chosen, times)) }
    fun recordFrom(source: RecordSource) { phone.post(SetRecordSource(source)) }
}

/** The lengths a loop can have next to the others, with how many bars each one is. */
fun lengthChoices(loopBars: Int): List<Pair<Float, Int>> = listOf(.5f, 1f, 2f).map { it to (loopBars * it).toInt() }.filter { it.second in 1..16 }

/** Where the loops are, in beats since they began, or null while they stand still. */
fun TapeSnapshot.beatsIn(beats: Double): Double? = when {
    !playing -> null
    pulled || braking -> (beats - zeroBeat).mod(loopBars * 4.0) // he may pull it back past bar 1
    else -> beats - zeroBeat
}

/** How much of one loop's own sound has gone by, from 0 to 1. */
fun TapeSnapshot.progressOf(loop: LoopSnapshot, beats: Double): Float {
    val long = when (loop.state) {
        LoopState.RECORDING -> return if (loop.firstSeconds != null) 1f else ((beats - loop.fromBeat) / (loop.untilBeat - loop.fromBeat).coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)
        else -> loop.bars * 4.0
    }
    val since = beatsIn(beats) ?: return 0f
    if (long <= 0) return 0f
    return (since.mod(loopBars * loop.times * 4.0).mod(long) / long).toFloat()
}
