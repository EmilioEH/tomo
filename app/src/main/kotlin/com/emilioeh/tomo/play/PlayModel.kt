package com.emilioeh.tomo.play

import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.ChordQuality
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.PlayGesture
import com.emilioeh.tomo.contracts.PlayTarget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

data class PlayState(
    val minor: Boolean = false,
    val seventh: Boolean = false,
    val hold: Boolean = false,
    /** The pad whose chord is sounding, as in [CHORD_PADS] or on Kid Lock, before Minor and +7th. */
    val chord: Chord? = null,
    val key: Key = Key(0, Scale.MAJOR),
    val pads: Set<Int> = emptySet(),
    /** The notes that sound because a finger holds a pad or a key. */
    val notes: Set<Int> = emptySet(),
    val drums: Set<DrumVoice> = emptySet(),
    val rhythm: Boolean = false,
    val keyLights: Boolean = false,
    val throws: Set<Int> = emptySet(),
    val throwsOnMelody: Boolean = false,
    val scene: Int? = null,
) {
    /** What the pad for [chord] plays right now. */
    fun changed(chord: Chord): Chord {
        val isMinor = minor || chord.quality == ChordQuality.MINOR || chord.quality == ChordQuality.MINOR_SEVENTH
        val isSeventh = seventh || chord.quality == ChordQuality.SEVENTH || chord.quality == ChordQuality.MINOR_SEVENTH
        val quality = when {
            isMinor && isSeventh -> ChordQuality.MINOR_SEVENTH
            isMinor -> ChordQuality.MINOR
            isSeventh -> ChordQuality.SEVENTH
            else -> ChordQuality.MAJOR
        }
        return Chord(chord.root, quality)
    }
}

/**
 * What fingers on the Play page and Kid Lock mean. It lives as long as the app, so folding loses nothing.
 * Main thread only. Every touch has a number, and a touch that ends always lets go of what it started.
 */
class PlayModel(private val target: PlayTarget) {
    private val _state = MutableStateFlow(PlayState())
    val state: StateFlow<PlayState> = _state

    /** True for an FM-1 that knows keys but no strings: they then play the chord's notes. */
    var stringsAreNotes = false

    private val chordFingers = LinkedHashMap<Long, Chord>()
    private val padFingers = mutableMapOf<Long, Pair<Int, Int>>() // pad and its note
    private val stringFingers = mutableMapOf<Long, Int>()
    private val drumFingers = mutableMapOf<Long, DrumVoice>()
    private val throwFingers = mutableMapOf<Long, Int>()
    private val notes = mutableMapOf<Int, Int>() // note to how many fingers hold it
    private var sounding: Chord? = null
    private var lastChord = Chord(0, ChordQuality.MAJOR)

    // ---- chords

    fun chordDown(finger: Long, pad: Chord) {
        chordFingers -= finger
        chordFingers[finger] = pad
        sound(pad, strike = true)
    }

    fun chordUp(finger: Long) {
        val pad = chordFingers.remove(finger) ?: return
        val still = chordFingers.values.lastOrNull()
        when {
            still != null -> sound(still, strike = false)
            _state.value.hold -> sound(pad, strike = false)
            else -> sound(null, strike = false)
        }
    }

    fun setMinor(on: Boolean) = change { it.copy(minor = on) }
    fun setSeventh(on: Boolean) = change { it.copy(seventh = on) }

    fun setHold(on: Boolean) {
        _state.update { it.copy(hold = on) }
        if (!on) {
            if (chordFingers.isEmpty()) sound(null, strike = false)
            val held = _state.value.throws - throwFingers.values.toSet()
            held.forEach(::endThrow)
        }
    }

    private fun change(change: (PlayState) -> PlayState) {
        _state.update(change)
        sound(_state.value.chord, strike = false)
    }

    private fun sound(pad: Chord?, strike: Boolean) {
        _state.update { it.copy(chord = pad) }
        val chord = pad?.let(_state.value::changed)
        if (chord == sounding && !strike) return
        sounding = chord
        if (chord != null) lastChord = chord
        target.perform(PlayGesture.PlayChord(chord))
    }

    /** Plays the chord that is on now, or else the last one, without any finger. */
    fun hearChord() {
        target.perform(PlayGesture.PlayChord(sounding ?: lastChord))
    }

    fun endHearChord() {
        if (sounding == null) target.perform(PlayGesture.PlayChord(null))
    }

    // ---- strings

    fun strum(finger: Long, string: Int) {
        if (!stringsAreNotes) {
            target.perform(PlayGesture.Strum(string))
            return
        }
        stringUp(finger)
        val note = lastChord.stringNote(string)
        stringFingers[finger] = note
        startNote(note)
    }

    fun stringUp(finger: Long) {
        stringFingers.remove(finger)?.let(::endNote)
    }

    // ---- scale pads

    fun padDown(finger: Long, pad: Int) {
        padUp(finger)
        val note = _state.value.key.note(pad)
        padFingers[finger] = pad to note
        startNote(note)
        showPads()
    }

    fun padUp(finger: Long) {
        val (_, note) = padFingers.remove(finger) ?: return
        endNote(note)
        showPads()
    }

    /** A key on the FM-1's own keyboard, drawn on its page. */
    fun noteDown(finger: Long, note: Int) {
        padUp(finger)
        padFingers[finger] = NO_PAD to note
        startNote(note)
        showPads()
    }

    fun setKey(key: Key) {
        val before = _state.value
        _state.update { it.copy(key = key) }
        if (sounding == null) {
            lastChord = Chord(key.root, if (key.scale == Scale.MINOR) ChordQuality.MINOR else ChordQuality.MAJOR)
        }
        if (before.keyLights) light(before.key, key)
    }

    private fun showPads() = _state.update { state -> state.copy(pads = padFingers.values.map { it.first }.filter { it != NO_PAD }.toSet(), notes = padFingers.values.map { it.second }.toSet()) }

    private fun startNote(note: Int) {
        val fingers = (notes[note] ?: 0) + 1
        notes[note] = fingers
        if (fingers == 1) target.perform(PlayGesture.Pad(note, VELOCITY))
    }

    private fun endNote(note: Int) {
        val fingers = (notes[note] ?: return) - 1
        if (fingers > 0) {
            notes[note] = fingers
        } else {
            notes -= note
            target.perform(PlayGesture.Pad(note, 0))
        }
    }

    // ---- drums and the beat

    fun drumDown(finger: Long, voice: DrumVoice) {
        drumFingers[finger] = voice
        target.perform(PlayGesture.Drum(voice))
        showDrums()
    }

    fun drumUp(finger: Long) {
        if (drumFingers.remove(finger) != null) showDrums()
    }

    private fun showDrums() = _state.update { it.copy(drums = drumFingers.values.toSet()) }

    fun setRhythm(playing: Boolean) {
        val done = target.perform(PlayGesture.Rhythm(playing))
        _state.update { it.copy(rhythm = playing && done) }
    }

    // ---- stock V16's key lights

    fun setKeyLights(on: Boolean) {
        val before = _state.value
        if (before.keyLights == on) return
        _state.update { it.copy(keyLights = on) }
        if (on) light(null, before.key) else light(before.key, null)
    }

    private fun light(from: Key?, to: Key?) {
        for (key in 0..HIGHEST_KEY) {
            val was = from != null && LOWEST_NOTE + key in from
            val now = to != null && LOWEST_NOTE + key in to
            if (was != now) target.perform(PlayGesture.KeyLight(key, now))
        }
    }

    // ---- LOOM-8

    fun setThrowsOnMelody(on: Boolean) {
        _state.value.throws.forEach(::endThrow)
        throwFingers.clear()
        _state.update { it.copy(throwsOnMelody = on) }
    }

    fun throwDown(finger: Long, pad: Int) {
        throwUp(finger)
        val state = _state.value
        if (state.hold && pad in state.throws && pad !in throwFingers.values) {
            endThrow(pad) // the second tap on a held one lets it go
            return
        }
        throwFingers[finger] = pad
        if (pad in state.throws) return
        _state.update { it.copy(throws = it.throws + pad) }
        target.perform(PlayGesture.Throw(throwNote(pad), true))
    }

    fun throwUp(finger: Long) {
        val pad = throwFingers.remove(finger) ?: return
        if (pad !in throwFingers.values && !_state.value.hold) endThrow(pad)
    }

    private fun endThrow(pad: Int) {
        if (pad !in _state.value.throws) return
        target.perform(PlayGesture.Throw(throwNote(pad), false))
        _state.update { it.copy(throws = it.throws - pad) }
    }

    private fun throwNote(pad: Int) = 72 + pad + if (_state.value.throwsOnMelody) 12 else 0

    fun scene(index: Int) {
        target.perform(PlayGesture.Scene(index))
        _state.update { it.copy(scene = index) }
    }

    // ---- letting go

    /** Every note stops at once, and the beat too unless [keepBeat]. */
    fun letGo(keepBeat: Boolean = false) {
        val beat = _state.value.rhythm
        if (beat && !keepBeat) target.perform(PlayGesture.Rhythm(false))
        target.perform(PlayGesture.LetGoOfEverything)
        forget()
        if (beat && keepBeat) _state.update { it.copy(rhythm = true) }
    }

    /** The sound now goes somewhere else and was already let go of, so only the screen has to follow. */
    fun forget() {
        chordFingers.clear()
        padFingers.clear()
        stringFingers.clear()
        drumFingers.clear()
        throwFingers.clear()
        notes.clear()
        sounding = null
        _state.update {
            it.copy(chord = null, pads = emptySet(), notes = emptySet(), drums = emptySet(), rhythm = false, keyLights = false, throws = emptySet(), scene = null)
        }
    }

    companion object {
        private const val VELOCITY = 100
        private const val NO_PAD = -1
        internal const val LOWEST_NOTE = 53 // the FM-1's first key is an F
        private const val HIGHEST_KEY = 26
    }
}
