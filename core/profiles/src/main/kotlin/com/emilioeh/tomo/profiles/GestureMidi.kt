package com.emilioeh.tomo.profiles

import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.ChordQuality
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.PlayGesture

interface MidiWrites {
    fun now(bytes: ByteArray)
    fun after(ms: Long, bytes: ByteArray)
}

interface GestureMidi {
    fun write(gesture: PlayGesture, out: MidiWrites): Boolean // false = this firmware cannot do it
}

/** Shared key constants for FoMni-1's 16 white strum strings on Ch 3 (`F3..G5`). */
object FomniKeys {
    val WHITE_KEY_NOTES: IntArray = intArrayOf(
        53, 55, 57, 59, 60, 62, 64, 65, 67, 69, 71, 72, 74, 76, 77, 79,
    )
    const val STRUM_NOTE_OFF_DELAY_MS: Long = 30L
}

fun gestureMidiFor(id: FirmwareId): GestureMidi = when (id) {
    FirmwareId.FOMNI -> FomniGestureMidi()
    FirmwareId.LOOM8 -> Loom8GestureMidi(KeyboardGestureMidi(knobControlsFor(id)))
    FirmwareId.STOCK_V16 -> StockV16GestureMidi(KeyboardGestureMidi(knobControlsFor(id)))
    else -> KeyboardGestureMidi(knobControlsFor(id), drumChannelOf(id))
}

private fun chordNotes(chord: Chord): IntArray {
    val root = ((chord.root % 12) + 12) % 12
    val base = 48 + root
    val intervals = when (chord.quality) {
        ChordQuality.MAJOR -> intArrayOf(0, 4, 7)
        ChordQuality.MINOR -> intArrayOf(0, 3, 7)
        ChordQuality.SEVENTH -> intArrayOf(0, 4, 7, 10)
        ChordQuality.MINOR_SEVENTH -> intArrayOf(0, 3, 7, 10)
    }
    return IntArray(intervals.size) { base + intervals[it] }
}

private fun buildChordTransition(channelIndex: Int, oldNotes: List<Int>, newNotes: IntArray, velocity: Int): ByteArray {
    val noteOffStatus = (0x80 + channelIndex).toByte()
    val noteOnStatus = (0x90 + channelIndex).toByte()
    val vel = velocity.coerceIn(1, 127).toByte()
    val out = ByteArray((oldNotes.size + newNotes.size) * 3)
    var pos = 0
    for (note in oldNotes) {
        out[pos++] = noteOffStatus
        out[pos++] = (note and 0x7F).toByte()
        out[pos++] = 0
    }
    for (note in newNotes) {
        out[pos++] = noteOnStatus
        out[pos++] = (note and 0x7F).toByte()
        out[pos++] = vel
    }
    return out
}

/**
 * FoMni-1 MIDI mapping (brief Section 4.1). Verified against `fm1-fomni/firmware/src/dsp/omni.c`:
 * `0xFA` starts playback (`play_start(1)`), and after ~0.6 s without ticks FoMni-1 falls back to
 * its own internal tempo. A7 adds lockstep `0xF8` ticks when Tomo leads the clock.
 */
private class FomniGestureMidi : GestureMidi {
    private val lock = Any()
    private var heldChordNotes: List<Int> = emptyList()

    override fun write(gesture: PlayGesture, out: MidiWrites): Boolean = when (gesture) {
        is PlayGesture.PlayChord -> {
            val packet = synchronized(lock) {
                val nextNotes = gesture.chord?.let(::chordNotes) ?: IntArray(0)
                val bytes = buildChordTransition(
                    channelIndex = 1, // Ch 2
                    oldNotes = heldChordNotes,
                    newNotes = nextNotes,
                    velocity = gesture.velocity,
                )
                heldChordNotes = nextNotes.toList()
                bytes
            }
            if (packet.isNotEmpty()) out.now(packet)
            true
        }

        is PlayGesture.Strum -> {
            if (gesture.zone !in 0..15) return false
            val note = FomniKeys.WHITE_KEY_NOTES[gesture.zone].toByte()
            val vel = gesture.velocity.coerceIn(1, 127).toByte()
            out.now(byteArrayOf(0x92.toByte(), note, vel))
            out.after(FomniKeys.STRUM_NOTE_OFF_DELAY_MS, byteArrayOf(0x82.toByte(), note, 0))
            true
        }

        is PlayGesture.Rhythm -> {
            val status = if (gesture.playing) 0xFA else 0xFC
            out.now(byteArrayOf(status.toByte()))
            true
        }

        PlayGesture.LetGoOfEverything -> {
            val packet = synchronized(lock) {
                val bytes = buildChordTransition(
                    channelIndex = 1,
                    oldNotes = heldChordNotes,
                    newNotes = IntArray(0),
                    velocity = 0,
                )
                heldChordNotes = emptyList()
                bytes
            }
            // FoMni-1 accepts no CC input, so never emit CC 123.
            if (packet.isNotEmpty()) out.now(packet)
            true
        }

        is PlayGesture.Knob,
        is PlayGesture.Pad,
        is PlayGesture.Drum,
        is PlayGesture.Throw,
        is PlayGesture.Scene,
        is PlayGesture.KeyLight,
        -> false
    }
}

/**
 * Where the drums are. With its factory setting Melodee only lets in Channels 1 to 4, one for each track, and its drums
 * start out on track 4 (`seq.c`, `midi_track()`).
 */
fun drumChannelOf(id: FirmwareId): Int = if (id == FirmwareId.MELODEE) 4 else 10

/** Every firmware whose keys are a piano. They differ in where the drums are and which knobs Tomo can turn. */
private class KeyboardGestureMidi(knobs: List<KnobControl>, drumChannel: Int = 10) : GestureMidi {
    private val drum = drumChannel - 1
    private val lock = Any()
    private val knobs = knobs.associateBy { it.id }
    private var heldChordNotes: List<Int> = emptyList()

    override fun write(gesture: PlayGesture, out: MidiWrites): Boolean = when (gesture) {
        is PlayGesture.Pad -> {
            val note = gesture.note.coerceIn(0, 127).toByte()
            val vel = gesture.velocity.coerceIn(0, 127)
            if (vel > 0) {
                out.now(byteArrayOf(0x90.toByte(), note, vel.toByte()))
            } else {
                out.now(byteArrayOf(0x80.toByte(), note, 0))
            }
            true
        }

        is PlayGesture.Drum -> {
            val note = (gesture.voice.note and 0x7F).toByte()
            val vel = gesture.velocity.coerceIn(1, 127).toByte()
            out.now(byteArrayOf((0x90 + drum).toByte(), note, vel))
            out.after(DRUM_NOTE_OFF_DELAY_MS, byteArrayOf((0x80 + drum).toByte(), note, 0))
            true
        }

        is PlayGesture.PlayChord -> {
            val packet = synchronized(lock) {
                val nextNotes = gesture.chord?.let(::chordNotes) ?: IntArray(0)
                val bytes = buildChordTransition(0, heldChordNotes, nextNotes, gesture.velocity)
                heldChordNotes = nextNotes.toList()
                bytes
            }
            if (packet.isNotEmpty()) out.now(packet)
            true
        }

        is PlayGesture.Knob -> {
            val knob = knobs[gesture.knobId] ?: return false
            out.now(byteArrayOf(0xB0.toByte(), knob.cc.toByte(), knob.valueAt(gesture.position).toByte()))
            true
        }

        PlayGesture.LetGoOfEverything -> {
            val packet = synchronized(lock) {
                val release = buildChordTransition(0, heldChordNotes, IntArray(0), 0)
                heldChordNotes = emptyList()
                release + byteArrayOf(0xB0.toByte(), 123, 0)
            }
            out.now(packet)
            true
        }

        is PlayGesture.Strum,
        is PlayGesture.Throw,
        is PlayGesture.Scene,
        is PlayGesture.Rhythm,
        is PlayGesture.KeyLight,
        -> false
    }
}

/**
 * LOOM-8 (`midicc.c`): Channel 11 is the whole song. Its notes 72 to 95 hold throws, its programs pick scenes.
 * Channel 10 is an effect there, so Tomo's drum pads would play nothing.
 */
private class Loom8GestureMidi(private val keys: GestureMidi) : GestureMidi {
    override fun write(gesture: PlayGesture, out: MidiWrites): Boolean = when (gesture) {
        is PlayGesture.Throw -> {
            if (gesture.note !in 72..95) return false
            val note = gesture.note.toByte()
            out.now(if (gesture.on) byteArrayOf(0x9A.toByte(), note, 100) else byteArrayOf(0x8A.toByte(), note, 0))
            true
        }

        is PlayGesture.Scene -> {
            if (gesture.index !in 0..31) return false
            out.now(byteArrayOf(0xCA.toByte(), gesture.index.toByte()))
            true
        }

        is PlayGesture.Drum -> false
        else -> keys.write(gesture, out)
    }
}

/** Stock V16: notes 0 to 26 light the 27 keys, left to right, without a sound (brief, Section 4.5). */
private class StockV16GestureMidi(private val keys: GestureMidi) : GestureMidi {
    override fun write(gesture: PlayGesture, out: MidiWrites): Boolean = when (gesture) {
        is PlayGesture.KeyLight -> {
            if (gesture.key !in 0 until KEY_LIGHTS) return false
            out.now(byteArrayOf(0x90.toByte(), gesture.key.toByte(), if (gesture.on) 100 else 0))
            true
        }

        // A note this low would light a key, not play.
        is PlayGesture.Pad -> gesture.note >= KEY_LIGHTS && keys.write(gesture, out)
        else -> keys.write(gesture, out)
    }
}

/** How many keys can light up on Stock V16; also the first note there that plays. */
const val KEY_LIGHTS: Int = 27

private const val DRUM_NOTE_OFF_DELAY_MS = 30L
