package com.emilioeh.tomo.audio

/** What makes a note sound: a [Timbre], a synthesizer's [com.emilioeh.tomo.audio.synth.Patch], or recordings. */
internal interface NoteSource {
    /** How long a note takes to go after it is let go, in frames. */
    val releaseFrames: Int

    /** 0 to 1: how much of a second and third player there is. */
    val chorus: Double get() = 0.0

    /** Seconds to slide from the last note to the next. Above 0 a part plays one note at a time. */
    val glide: Double get() = 0.0

    /** Null while he has not shaped it. */
    val touch: Touch? get() = null
    val after: After? get() = null

    /** The sound as Tomo made it, for one that he shaped. Notes that sound go along when he shapes it further. */
    val plain: NoteSource get() = this
}
