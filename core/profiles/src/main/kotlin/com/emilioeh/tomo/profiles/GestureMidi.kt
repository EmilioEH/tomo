package com.emilioeh.tomo.profiles

import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.ChordQuality
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.PlayGesture
import kotlin.math.roundToInt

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
    FirmwareId.MELODEE -> MelodeeGestureMidi()
    else -> BaselineKeyboardGestureMidi()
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

private class MelodeeGestureMidi : GestureMidi {
    private val lock = Any()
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
            out.now(byteArrayOf(0x99.toByte(), note, vel))
            out.after(DRUM_NOTE_OFF_DELAY_MS, byteArrayOf(0x89.toByte(), note, 0))
            true
        }

        is PlayGesture.PlayChord -> {
            val packet = synchronized(lock) {
                val nextNotes = gesture.chord?.let(::chordNotes) ?: IntArray(0)
                val bytes = buildChordTransition(
                    channelIndex = 0, // Ch 1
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

        is PlayGesture.Knob -> {
            val cc = MELODEE_KNOB_CC[gesture.knobId] ?: return false
            val value = (gesture.position.coerceIn(0f, 1f) * 127f).roundToInt().coerceIn(0, 127)
            out.now(byteArrayOf(0xB0.toByte(), cc.toByte(), value.toByte()))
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

    private companion object {
        const val DRUM_NOTE_OFF_DELAY_MS = 30L
        val MELODEE_KNOB_CC = mapOf(
            "cutoff" to 74,
            "cutoff_alt" to 74,
            "resonance" to 71,
            "res_alt" to 71,
            "level" to 7,
            "pan" to 10,
            "attack" to 73,
            "decay" to 75,
            "sustain" to 64,
            "release" to 72,
            "mod" to 1,
            "glide" to 5,
        )
    }
}

private class BaselineKeyboardGestureMidi : GestureMidi {
    private val lock = Any()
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
            out.now(byteArrayOf(0x99.toByte(), note, vel))
            out.after(30L, byteArrayOf(0x89.toByte(), note, 0))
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
        is PlayGesture.Knob,
        is PlayGesture.KeyLight,
        -> false
    }
}
