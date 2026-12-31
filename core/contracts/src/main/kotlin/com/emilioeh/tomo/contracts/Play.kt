package com.emilioeh.tomo.contracts

/** What a chord is made of: [steps] are half tones above its root, within one octave. The first four are in every version of Tomo. */
enum class ChordQuality(val minor: Boolean, vararg val steps: Int) {
    MAJOR(false, 0, 4, 7), MINOR(true, 0, 3, 7), SEVENTH(false, 0, 4, 7, 10), MINOR_SEVENTH(true, 0, 3, 7, 10),
    SIXTH(false, 0, 4, 7, 9), MINOR_SIXTH(true, 0, 3, 7, 9), NINTH(false, 0, 2, 4, 7), MINOR_NINTH(true, 0, 2, 3, 7),

    /** The third gives way to the note above it, so it is neither sunny nor moody by itself. */
    SUS(false, 0, 5, 7), MINOR_SUS(true, 0, 5, 7),
}

data class Chord(val root: Int, val quality: ChordQuality) // root 0 = C .. 11 = B
enum class DrumVoice(val note: Int) { KICK(36), SNARE(38), CLOSED_HAT(42), CLAP(39) }

sealed interface PlayGesture {
    data class PlayChord(val chord: Chord?, val velocity: Int = 100) : PlayGesture // null lets go
    data class Strum(val zone: Int, val velocity: Int = 100) : PlayGesture         // zone 0..15
    data class Pad(val note: Int, val velocity: Int) : PlayGesture                 // velocity 0 lets go
    data class Drum(val voice: DrumVoice, val velocity: Int = 100) : PlayGesture
    data class Throw(val note: Int, val on: Boolean) : PlayGesture                 // LOOM-8, 72..95
    data class Scene(val index: Int) : PlayGesture                                 // LOOM-8, 0..7
    data class Rhythm(val playing: Boolean) : PlayGesture
    data class Knob(val knobId: String, val position: Float) : PlayGesture         // position 0..1
    data class KeyLight(val key: Int, val on: Boolean) : PlayGesture               // Stock V16, 0..26
    data object LetGoOfEverything : PlayGesture
}

/** The FM-1 link and the built-in preview synth both implement this. */
interface PlayTarget {
    /** Any thread, never blocks. False when this target cannot do the gesture. */
    fun perform(gesture: PlayGesture): Boolean
}
